package com.example.launchermetro.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

/**
 * User folders in SharedPreferences. An app belongs to at most one folder: adding it to a folder
 * removes it from the others. [folders] order is the display order of folders.
 *
 * Saved state is read on first use. Call [seedIfFirstRun] off the main thread before the first UI
 * read. Each mutation updates [folders] at once and saves asynchronously.
 */
class FolderStore(context: Context) {

    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(FOLDER_PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val lock = Any()
    private var loaded = false
    private var hasSavedState = false

    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    /**
     * Saves the default folders built from [categories] (packageName to ApplicationInfo.category,
     * in display order), but only if no folder state was ever saved. Safe to call on every load.
     */
    fun seedIfFirstRun(categories: Map<String, Int>) {
        synchronized(lock) {
            ensureLoadedLocked()
            if (hasSavedState) return
            commitLocked(defaultFolders(categories))
        }
    }

    /** Creates a folder at the end of [folders]. Its [packages] are removed from other folders. */
    fun create(name: String, packages: List<String>): Folder {
        synchronized(lock) {
            ensureLoadedLocked()
            val members = packages.distinct()
            val folder = Folder(UUID.randomUUID().toString(), name, members)
            commitLocked(_folders.value.map { it.without(members) } + folder)
            return folder
        }
    }

    /** Adds [packageName] to folder [folderId] and removes it from any other folder. */
    fun addApp(folderId: String, packageName: String) {
        synchronized(lock) {
            ensureLoadedLocked()
            if (_folders.value.none { it.id == folderId }) return
            commitLocked(
                _folders.value.map { folder ->
                    when {
                        folder.id != folderId -> folder.without(listOf(packageName))
                        packageName in folder.packages -> folder
                        else -> folder.copy(packages = folder.packages + packageName)
                    }
                },
            )
        }
    }

    /** Removes [packageName] from folder [folderId]. The folder stays, even when it becomes empty. */
    fun removeApp(folderId: String, packageName: String) {
        synchronized(lock) {
            ensureLoadedLocked()
            val current = _folders.value
            if (current.none { it.id == folderId && packageName in it.packages }) return
            commitLocked(
                current.map { if (it.id == folderId) it.without(listOf(packageName)) else it },
            )
        }
    }

    /** Replaces the folder list with [transform] of it, in one update. Unchanged lists are not saved. */
    internal fun update(transform: (List<Folder>) -> List<Folder>) {
        synchronized(lock) {
            ensureLoadedLocked()
            val current = _folders.value
            val next = transform(current)
            if (next != current) commitLocked(next)
        }
    }

    fun rename(folderId: String, name: String) {
        synchronized(lock) {
            ensureLoadedLocked()
            val current = _folders.value
            if (current.none { it.id == folderId }) return
            commitLocked(current.map { if (it.id == folderId) it.copy(name = name) else it })
        }
    }

    /** Deletes folder [folderId]. Its apps return to the top level. */
    fun delete(folderId: String) {
        synchronized(lock) {
            ensureLoadedLocked()
            val current = _folders.value
            if (current.none { it.id == folderId }) return
            commitLocked(current.filterNot { it.id == folderId })
        }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val raw = prefs.getString(FOLDER_PREFS_KEY, null)
        hasSavedState = raw != null
        _folders.value = raw?.let(::decodeFolders).orEmpty()
    }

    private fun commitLocked(next: List<Folder>) {
        _folders.value = next
        prefs.edit { putString(FOLDER_PREFS_KEY, encodeFolders(next)) }
        hasSavedState = true
    }

    private fun Folder.without(removed: Collection<String>): Folder =
        if (packages.none { it in removed }) this else copy(packages = packages.filterNot { it in removed })
}

// Each field is URL-encoded, so raw '|', ',' and '\n' never occur inside a field.
private const val RECORD_SEPARATOR = "\n"
private const val FIELD_SEPARATOR = "|"
private const val LIST_SEPARATOR = ","

private fun encodeFolders(folders: List<Folder>): String =
    folders.joinToString(RECORD_SEPARATOR) { folder ->
        listOf(
            encodeField(folder.id),
            encodeField(folder.name),
            folder.packages.joinToString(LIST_SEPARATOR) { encodeField(it) },
        ).joinToString(FIELD_SEPARATOR)
    }

private fun decodeFolders(raw: String): List<Folder> =
    raw.split(RECORD_SEPARATOR).mapNotNull { line ->
        runCatching {
            val parts = line.split(FIELD_SEPARATOR, limit = 3)
            if (parts.size != 3) return@runCatching null
            val id = decodeField(parts[0])
            Folder(
                id = id,
                name = migratedFolderName(id, decodeField(parts[1])),
                packages = parts[2].split(LIST_SEPARATOR).filter { it.isNotEmpty() }.map(::decodeField),
            )
        }.getOrNull()
    }

private fun encodeField(value: String): String = URLEncoder.encode(value, "UTF-8")

private fun decodeField(value: String): String = URLDecoder.decode(value, "UTF-8")
