package com.example.launchermetro.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

/**
 * Sections and the section of each item, in SharedPreferences: one JSON list of sections, and one
 * entry per assigned item, plus one per pinned item (see [TilePin]). Every change is ignored before the first [load]. Each change updates
 * [state] at once and saves asynchronously.
 */
internal class SectionStore(context: Context) {

    /** First opened by [load], which runs off the main thread. */
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(SECTION_PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val lock = Any()
    private var loaded = false

    private val _state = MutableStateFlow(SectionState(DEFAULT_SECTIONS, emptyMap()))
    val state: StateFlow<SectionState> = _state.asStateFlow()

    /**
     * Reads the saved state on the first call, seeding [DEFAULT_SECTIONS] if there is none. Then
     * assigns every app never seen before to its section in [defaults] (packageName to section id),
     * or to the fallback if that section was deleted. Call off the main thread.
     */
    fun load(defaults: Map<String, String>) {
        synchronized(lock) {
            val current = if (loaded) _state.value else readState()
            val added = defaults
                .filterKeys { it !in current.assignments }
                .mapValues { (_, id) -> if (current.has(id)) id else FALLBACK_SECTION_ID }
            prefs.edit {
                if (!loaded) putString(SECTION_PREFS_KEY, encode(current.sections))
                added.forEach { (key, id) -> putString(SECTION_ITEM_PREFIX + key, id) }
            }
            _state.value = current.copy(assignments = current.assignments + added)
            loaded = true
        }
    }

    /** Moves [key] to [sectionId]. A change of section drops the pin of [key]. */
    fun assign(key: String, sectionId: String) {
        synchronized(lock) {
            val current = _state.value
            if (!loaded || !current.has(sectionId) || current.assignments[key] == sectionId) return
            val next = current.copy(
                assignments = current.assignments + (key to sectionId),
                pins = current.pins - key,
            ).withCleanPortrait()
            prefs.edit {
                putString(SECTION_ITEM_PREFIX + key, sectionId)
                remove(SECTION_PIN_PREFIX + key)
                writePortrait(current, next)
            }
            _state.value = next
        }
    }

    /**
     * Puts [key] in [sectionId] and fixes it to the cell ([column], [row]) of that section, in one
     * state update. The stamp is the highest existing one plus 1. Ignored for an unknown section,
     * a negative cell, or when the section and cell are already these.
     */
    fun place(key: String, sectionId: String, column: Int, row: Int, span: Int = 0, rowSpan: Int = 0) {
        if (column < 0 || row < 0) return
        // Invalid sizes count as unknown.
        val validSpan = span.takeIf { it in 0..MAX_PIN_SPAN } ?: 0
        val validRowSpan = rowSpan.takeIf { it in 0..MAX_PIN_SPAN } ?: 0
        synchronized(lock) {
            val current = _state.value
            if (!loaded || !current.has(sectionId)) return
            val old = current.pins[key]
            if (current.sectionOf(key) == sectionId && old != null && old.column == column && old.row == row &&
                old.span == validSpan && old.rowSpan == validRowSpan
            ) return
            val pin = TilePin(
                column,
                row,
                (current.pins.values.maxOfOrNull { it.stamp } ?: 0L) + 1L,
                validSpan,
                validRowSpan,
            )
            val next = current.copy(
                assignments = current.assignments + (key to sectionId),
                pins = current.pins + (key to pin),
            ).withCleanPortrait()
            prefs.edit {
                putString(SECTION_ITEM_PREFIX + key, sectionId)
                putString(SECTION_PIN_PREFIX + key, encodePin(pin))
                writePortrait(current, next)
            }
            _state.value = next
        }
    }

    /**
     * Applies [transform] to the assignments and pins in one state update and saves what changed.
     * [transform] must keep the sections as they are. Ignored before [load].
     */
    fun edit(transform: (SectionState) -> SectionState) {
        synchronized(lock) {
            val current = _state.value
            if (!loaded) return
            val next = transform(current).withCleanPortrait()
            if (next == current) return
            prefs.edit {
                writePortrait(current, next)
                for ((key, id) in next.assignments) {
                    if (current.assignments[key] != id) putString(SECTION_ITEM_PREFIX + key, id)
                }
                for (key in current.assignments.keys) {
                    if (key !in next.assignments) remove(SECTION_ITEM_PREFIX + key)
                }
                for ((key, pin) in next.pins) {
                    if (current.pins[key] != pin) putString(SECTION_PIN_PREFIX + key, encodePin(pin))
                }
                for (key in current.pins.keys) {
                    if (key !in next.pins) remove(SECTION_PIN_PREFIX + key)
                }
            }
            _state.value = next
        }
    }

    /** Adds a section at the end. Returns its id, or null when [name] is blank. */
    fun create(name: String): String? {
        val validName = validName(name) ?: return null
        synchronized(lock) {
            if (!loaded) return null
            val id = UUID.randomUUID().toString()
            commitSectionsLocked(_state.value.sections + SectionInfo(id, validName))
            return id
        }
    }

    /** False when [name] is blank or there is no section [id]. */
    fun rename(id: String, name: String): Boolean {
        val validName = validName(name) ?: return false
        synchronized(lock) {
            val current = _state.value
            if (!loaded || !current.has(id)) return false
            commitSectionsLocked(current.sections.map { if (it.id == id) it.copy(name = validName) else it })
            return true
        }
    }

    fun move(id: String, toIndex: Int) {
        synchronized(lock) {
            val sections = _state.value.sections.toMutableList()
            val from = sections.indexOfFirst { it.id == id }
            if (!loaded || from < 0) return
            val section = sections.removeAt(from)
            sections.add(toIndex.coerceIn(0, sections.size), section)
            commitSectionsLocked(sections)
        }
    }

    /** Deletes section [id] and assigns its items to the fallback section. */
    fun delete(id: String) {
        synchronized(lock) {
            val current = _state.value
            if (!loaded || id == FALLBACK_SECTION_ID || !current.has(id)) return
            val sections = current.sections.filterNot { it.id == id }
            val orphans = current.assignments.filterValues { it == id }.keys
            val next = SectionState(
                sections,
                current.assignments + orphans.associateWith { FALLBACK_SECTION_ID },
                current.pins - orphans,
                current.portraitOrders,
                current.portraitLayouts,
            ).withCleanPortrait()
            prefs.edit {
                putString(SECTION_PREFS_KEY, encode(sections))
                orphans.forEach {
                    putString(SECTION_ITEM_PREFIX + it, FALLBACK_SECTION_ID)
                    remove(SECTION_PIN_PREFIX + it)
                }
                writePortrait(current, next)
            }
            _state.value = next
        }
    }

    private fun commitSectionsLocked(sections: List<SectionInfo>) {
        prefs.edit { putString(SECTION_PREFS_KEY, encode(sections)) }
        _state.value = _state.value.copy(sections = sections)
    }

    private fun readState(): SectionState {
        val saved = prefs.getString(SECTION_PREFS_KEY, null)?.let(::decode) ?: DEFAULT_SECTIONS
        // The fallback must always exist, even if the saved list is damaged.
        val sections = if (saved.any { it.id == FALLBACK_SECTION_ID }) {
            saved
        } else {
            saved + DEFAULT_SECTIONS.first { it.id == FALLBACK_SECTION_ID }
        }
        val assignments = HashMap<String, String>()
        val pins = HashMap<String, TilePin>()
        val portrait = HashMap<String, List<String>>()
        val layouts = HashMap<String, PortraitLayout>()
        for ((key, value) in prefs.all) {
            if (value !is String) continue
            if (key.startsWith(SECTION_PORTRAIT_LAYOUT_PREFIX)) {
                decodeLayout(value)?.let { layouts[key.removePrefix(SECTION_PORTRAIT_LAYOUT_PREFIX)] = it }
            } else if (key.startsWith(SECTION_PORTRAIT_PREFIX)) {
                decodeKeys(value)?.let { portrait[key.removePrefix(SECTION_PORTRAIT_PREFIX)] = it }
            } else if (key.startsWith(SECTION_ITEM_PREFIX)) {
                assignments[key.removePrefix(SECTION_ITEM_PREFIX)] = value
            } else if (key.startsWith(SECTION_PIN_PREFIX)) {
                // A damaged value is skipped.
                decodePin(value)?.let { pins[key.removePrefix(SECTION_PIN_PREFIX)] = it }
            }
        }
        return SectionState(sections, assignments, pins, portrait, layouts)
    }

    /** Saves the portrait orders that differ between [old] and [next]; an empty one is removed. */
    private fun android.content.SharedPreferences.Editor.writePortrait(old: SectionState, next: SectionState) {
        if (old.portraitLayouts !== next.portraitLayouts) {
            for ((id, layout) in next.portraitLayouts) {
                if (old.portraitLayouts[id] != layout) putString(SECTION_PORTRAIT_LAYOUT_PREFIX + id, encodeLayout(layout))
            }
            for (id in old.portraitLayouts.keys) {
                if (id !in next.portraitLayouts) remove(SECTION_PORTRAIT_LAYOUT_PREFIX + id)
            }
        }
        if (old.portraitOrders === next.portraitOrders) return
        for ((id, keys) in next.portraitOrders) {
            if (old.portraitOrders[id] != keys) putString(SECTION_PORTRAIT_PREFIX + id, JSONArray(keys).toString())
        }
        for (id in old.portraitOrders.keys) {
            if (id !in next.portraitOrders) remove(SECTION_PORTRAIT_PREFIX + id)
        }
    }

    private fun encodeLayout(layout: PortraitLayout): String {
        val pins = JSONObject()
        layout.pins.forEach { (key, pin) -> pins.put(key, JSONArray().put(pin.column).put(pin.row)) }
        return JSONObject().put("c", layout.columns).put("p", pins).toString()
    }

    /** Null when damaged; a bad pin is skipped, not the whole layout. */
    private fun decodeLayout(raw: String): PortraitLayout? = try {
        val json = JSONObject(raw)
        val columns = json.getInt("c")
        val source = json.getJSONObject("p")
        val pins = LinkedHashMap<String, PortraitPin>()
        for (key in source.keys()) {
            val cell = source.optJSONArray(key) ?: continue
            val column = cell.optInt(0, -1)
            val row = cell.optInt(1, -1)
            if (column in 0 until columns && row in 0..MAX_PORTRAIT_ROW && pins.size < MAX_PORTRAIT_ORDER) {
                pins[key] = PortraitPin(column, row)
            }
        }
        if (columns in MIN_PORTRAIT_COLUMNS..MAX_PORTRAIT_COLUMNS && pins.isNotEmpty()) PortraitLayout(columns, pins) else null
    } catch (e: JSONException) {
        null
    }

    private fun decodeKeys(raw: String): List<String>? = try {
        val array = JSONArray(raw)
        (0 until array.length()).map { array.getString(it) }
    } catch (e: JSONException) {
        null
    }

    /** "column,row,stamp", plus ",span,rowSpan" when a size is known. Old three-field pins still load. */
    private fun encodePin(pin: TilePin): String {
        val base = "${pin.column},${pin.row},${pin.stamp}"
        return if (pin.span == 0 && pin.rowSpan == 0) base else "$base,${pin.span},${pin.rowSpan}"
    }

    private fun decodePin(raw: String): TilePin? {
        val parts = raw.split(',')
        if (parts.size != 3 && parts.size != 5) return null
        val column = parts[0].toIntOrNull() ?: return null
        val row = parts[1].toIntOrNull() ?: return null
        val stamp = parts[2].toLongOrNull() ?: return null
        if (column < 0 || row < 0) return null
        // A bad size is unknown (0), not a reason to lose the pin.
        val span = parts.getOrNull(3)?.toIntOrNull()?.takeIf { it in 0..MAX_PIN_SPAN } ?: 0
        val rowSpan = parts.getOrNull(4)?.toIntOrNull()?.takeIf { it in 0..MAX_PIN_SPAN } ?: 0
        return TilePin(column, row, stamp, span, rowSpan)
    }

    private fun encode(sections: List<SectionInfo>): String {
        val array = JSONArray()
        sections.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name)) }
        return array.toString()
    }

    private fun decode(raw: String): List<SectionInfo>? = try {
        val array = JSONArray(raw)
        (0 until array.length())
            .map { index ->
                val json = array.getJSONObject(index)
                val id = json.getString("id")
                SectionInfo(id, migratedSectionName(id, json.getString("name")))
            }
            .distinctBy { it.id }
    } catch (e: JSONException) {
        null
    }

    /** Trimmed and cut to [SECTION_NAME_MAX_LENGTH], without splitting an emoji. Null if blank. */
    private fun validName(name: String): String? {
        val trimmed = name.trim()
        val cut = trimmed.take(SECTION_NAME_MAX_LENGTH)
        val whole = if (cut.lastOrNull()?.isHighSurrogate() == true) cut.dropLast(1) else cut
        return whole.trimEnd().takeIf { it.isNotEmpty() }
    }
}
