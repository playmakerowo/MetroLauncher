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
)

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
) {
    private val ids = sections.mapTo(HashSet()) { it.id }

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
        LauncherSection(it.id, it.name, itemsBySection.getValue(it.id), pinsBySection[it.id] ?: emptyMap())
    }
}
