package com.example.launchermetro.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Packages opened from the launcher, newest first, no duplicates, in SharedPreferences as one
 * comma-separated string. [load] and [record] touch the disk: call them off the main thread.
 */
internal class RecentAppsStore(context: Context) {

    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(RECENT_PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val lock = Any()
    private var loaded = false

    private val _packages = MutableStateFlow<List<String>>(emptyList())
    val packages: StateFlow<List<String>> = _packages.asStateFlow()

    /** Reads the saved list on the first call. */
    fun load() {
        synchronized(lock) { loadLocked() }
    }

    /** Moves [packageName] to the front, keeps at most [RECENT_APPS_STORED_MAX], and saves. */
    fun record(packageName: String) {
        if (packageName.isBlank() || ',' in packageName) return
        synchronized(lock) {
            loadLocked()
            val updated = (listOf(packageName) + _packages.value.filter { it != packageName })
                .take(RECENT_APPS_STORED_MAX)
            prefs.edit { putString(RECENT_PREFS_KEY, updated.joinToString(",")) }
            _packages.value = updated
        }
    }

    private fun loadLocked() {
        if (loaded) return
        _packages.value = prefs.getString(RECENT_PREFS_KEY, null)
            ?.split(',')?.filter { it.isNotEmpty() }?.distinct()?.take(RECENT_APPS_STORED_MAX)
            ?: emptyList()
        loaded = true
    }
}
