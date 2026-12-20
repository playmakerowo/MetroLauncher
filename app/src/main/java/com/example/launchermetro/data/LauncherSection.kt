package com.example.launchermetro.data

import androidx.compose.runtime.Immutable

/** The section that takes items with no other section. It can be renamed and moved, not deleted. */
const val FALLBACK_SECTION_ID = "other"

/**
 * A tile fixed to a cell of its section. [column] and [row] count from the section's top-left
 * cell, from 0. A higher [stamp] means it was placed later and wins when two pins overlap; the
 * grid resolves that.
 */
@Immutable
data class TilePin(
    val column: Int,
    val row: Int,
    val stamp: Long,
    /** Columns and rows the tile covered when it was dropped. 0 = unknown (saved by an older version). */
    val span: Int = 0,
    val rowSpan: Int = 0,
)

/**
 * A titled group of tiles on the home grid. [items] has visible items only and may be empty.
 * [pins] holds the pins by [LauncherItem.key], only for items in [items]. [MoreAppsEntry] has a pin
 * (and sits in exactly one section) only after the user placed it; a pin for it means "placed by
 * the user". Items without a pin are packed by the grid as before.
 */
@Immutable
data class LauncherSection(
    val id: String,
    val name: String,
    val items: List<LauncherItem>,
    val pins: Map<String, TilePin> = emptyMap(),
    /**
     * Item keys in the order chosen in portrait. Empty = never reordered there. May include keys
     * not in [items] (hidden ones keep their place); keys of [items] missing here go last.
     */
    val portraitOrder: List<String> = emptyList(),
    /** Exact portrait cells chosen by the user. Null = never placed in portrait. */
    val portraitLayout: PortraitLayout? = null,
)

/** Cell of a tile in a portrait layout, counted from the section's top-left cell, from 0. */
@Immutable
data class PortraitPin(val column: Int, val row: Int)

/**
 * Portrait places by [LauncherItem.key]. [columns] is the column count the pins were made for;
 * with another count the UI repacks, and the saved pins stay for when the count comes back.
 */
@Immutable
data class PortraitLayout(val columns: Int, val pins: Map<String, PortraitPin>)

/**
 * True while the user has not renamed this section: [LauncherSection.name] is blank and the UI
 * shows the string resource for [LauncherSection.id] (home, video, games, social, other).
 */
val LauncherSection.isDefaultName: Boolean get() = name.isBlank()

private val MOVABLE_WIDGET_KEYS = MOVABLE_WIDGETS.mapTo(HashSet()) { it.key }

/** Identity of a section, without its items. */
internal data class SectionInfo(val id: String, val name: String)

/**
 * Sections in display order, and the section of each item by [LauncherItem.key]. Folders and
 * built-in tiles without an assignment belong to the home section. [pins] are by item key; they
 * live here so a section change and its pin are always published together.
 */
internal data class SectionState(
    val sections: List<SectionInfo>,
    val assignments: Map<String, String>,
    val pins: Map<String, TilePin> = emptyMap(),
    /** Portrait order by section id (see [LauncherSection.portraitOrder]). */
    val portraitOrders: Map<String, List<String>> = emptyMap(),
    /** Portrait layout by section id (see [LauncherSection.portraitLayout]). */
    val portraitLayouts: Map<String, PortraitLayout> = emptyMap(),
) {
    private val ids = sections.mapTo(HashSet()) { it.id }

    /**
     * Same state with every portrait layout cleaned: only existing sections, only keys of that
     * section (hidden ones keep their pin), columns in [MIN_PORTRAIT_COLUMNS]..[MAX_PORTRAIT_COLUMNS],
     * column inside the columns, row in 0..[MAX_PORTRAIT_ROW], at most [MAX_PORTRAIT_ORDER] pins;
     * "Más apps" as in [withCleanPortrait]. A layout with no pins is removed. Returns this when
     * nothing changes.
     */
    private fun withCleanLayouts(): SectionState {
        if (portraitLayouts.isEmpty()) return this
        val placed = placedMoreAppsSection()
        var floatingTaken = false
        val clean = LinkedHashMap<String, PortraitLayout>()
        for (info in sections) {
            val id = info.id
            val layout = portraitLayouts[id] ?: continue
            if (layout.columns !in MIN_PORTRAIT_COLUMNS..MAX_PORTRAIT_COLUMNS) continue
            val pins = LinkedHashMap<String, PortraitPin>()
            for ((key, pin) in layout.pins) {
                if (pins.size >= MAX_PORTRAIT_ORDER) break
                if (pin.column !in 0 until layout.columns || pin.row !in 0..MAX_PORTRAIT_ROW) continue
                val belongs = when {
                    key != MORE_APPS_KEY -> sectionOf(key) == id
                    placed != null -> placed == id
                    floatingTaken -> false
                    else -> true.also { floatingTaken = true }
                }
                if (belongs) pins[key] = pin
            }
            if (pins.isNotEmpty()) clean[id] = if (pins == layout.pins) layout else PortraitLayout(layout.columns, pins)
        }
        return if (clean == portraitLayouts) this else copy(portraitLayouts = clean)
    }

    /** Moves the portrait pin of [from] to [to] in the same section (a folder takes an app's place). */
    fun withPortraitPinMoved(from: String, to: String): SectionState {
        val changed = portraitLayouts.mapValues { (_, layout) ->
            val pin = layout.pins[from] ?: return@mapValues layout
            layout.copy(pins = layout.pins - from + (to to pin))
        }
        return if (changed == portraitLayouts) this else copy(portraitLayouts = changed)
    }

    /** Drops the portrait pins of [keys]. */
    fun withoutPortraitPins(keys: Set<String>): SectionState {
        val changed = portraitLayouts.mapValues { (_, layout) ->
            if (layout.pins.keys.none { it in keys }) layout else layout.copy(pins = layout.pins - keys)
        }
        return if (changed == portraitLayouts) this else copy(portraitLayouts = changed)
    }

    /**
     * Same state with every portrait order cleaned: no list for a missing section, no duplicates,
     * only keys that belong to that section now, at most [MAX_PORTRAIT_ORDER] each. Returns this
     * when nothing changes.
     */
    fun withCleanPortrait(): SectionState = withCleanOrders().withCleanLayouts()

    private fun withCleanOrders(): SectionState {
        if (portraitOrders.isEmpty()) return this
        val clean = HashMap<String, List<String>>()
        // "Más apps" belongs to the section it is pinned in; while floating it may be in one list only.
        val placed = placedMoreAppsSection()
        var floatingTaken = false
        for (info in sections) {
            val id = info.id
            // A section with a layout no longer uses the order saved by 1.1.0.
            if (id in portraitLayouts) continue
            val keys = portraitOrders[id] ?: continue
            val kept = keys.asSequence().distinct().filter {
                when {
                    it != MORE_APPS_KEY -> sectionOf(it) == id
                    placed != null -> placed == id
                    floatingTaken -> false
                    else -> true.also { floatingTaken = true }
                }
            }.take(MAX_PORTRAIT_ORDER).toList()
            if (kept.isNotEmpty()) clean[id] = if (kept == keys) keys else kept
        }
        return if (clean == portraitOrders) this else copy(portraitOrders = clean)
    }

    fun has(sectionId: String): Boolean = sectionId in ids

    /**
     * Section where the user placed [MoreAppsEntry]: it has a pin and an assignment to a section
     * that exists. Null otherwise (never moved, section deleted, damaged data): automatic place.
     */
    fun placedMoreAppsSection(): String? {
        if (MORE_APPS_KEY !in pins) return null
        return assignments[MORE_APPS_KEY]?.takeIf { it in ids }
    }

    fun sectionOf(key: String): String {
        val assigned = assignments[key]
        if (assigned != null && assigned in ids) return assigned
        val startsAtHome = key in MOVABLE_WIDGET_KEYS || key.startsWith(FOLDER_KEY_PREFIX)
        return if (startsAtHome && HOME_SECTION_ID in ids) HOME_SECTION_ID else FALLBACK_SECTION_ID
    }
}

/**
 * Splits [visibleItems] into the sections of [state], keeping their relative order, and adds
 * [MoreAppsEntry]: in the section the user placed it in (see [SectionState.placedMoreAppsSection]),
 * else at the end of the last section that has items; when everything is hidden, in the last
 * section, so the user can still reach it. Empty sections are included.
 */
internal fun buildLauncherSections(
    visibleItems: List<LauncherItem>,
    state: SectionState,
): List<LauncherSection> {
    val itemsBySection = state.sections.associate { it.id to ArrayList<LauncherItem>() }
    val pinsBySection = HashMap<String, MutableMap<String, TilePin>>()
    for (item in visibleItems) {
        val sectionId = state.sectionOf(item.key)
        itemsBySection.getValue(sectionId) += item
        val pin = state.pins[item.key] ?: continue
        pinsBySection.getOrPut(sectionId) { HashMap() }[item.key] = pin
    }
    val placedMoreApps = state.placedMoreAppsSection()
    if (placedMoreApps != null) {
        itemsBySection.getValue(placedMoreApps) += MoreAppsEntry
        pinsBySection.getOrPut(placedMoreApps) { HashMap() }[MORE_APPS_KEY] = state.pins.getValue(MORE_APPS_KEY)
    } else {
        val moreAppsSection = state.sections.lastOrNull { itemsBySection.getValue(it.id).isNotEmpty() }
            ?: state.sections.last()
        itemsBySection.getValue(moreAppsSection.id) += MoreAppsEntry
    }
    return state.sections.map {
        LauncherSection(
            it.id,
            it.name,
            itemsBySection.getValue(it.id),
            pinsBySection[it.id] ?: emptyMap(),
            state.portraitOrders[it.id] ?: emptyList(),
            state.portraitLayouts[it.id],
        )
    }
}
