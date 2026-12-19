package com.example.launchermetro.ui.tiles

import kotlin.math.abs

/** Lazy item index and item key of the tile, or slot, that should receive focus. */
internal class FocusTarget(val groupIndex: Int, val key: String)

/**
 * The tile in use [key] left the home screen: where it was. [sectionOrder] has the ids of all the sections at that moment,
 * in display order. [resolvedKey] is the focus target chosen for it, once known.
 */
internal class GoneFocus(val key: String, val cell: SlotTarget, val sectionOrder: List<String>, hadFocus: Boolean) {
    var resolvedKey: String? = null

    /** The tile had the focus, or was about to get it, so the grid must give it to another one. False once that is done. */
    var hadFocus: Boolean = hadFocus
        private set

    fun onRestored() {
        hadFocus = false
    }
}

/** The group and tile for item [key], or null when no group has it. */
internal fun findTile(groups: List<SectionGroup>, key: String): Pair<SectionGroup, PlacedTile>? {
    for (sectionGroup in groups) {
        for (column in sectionGroup.group.columns) {
            column.tiles.firstOrNull { it.item.key == key }?.let { return sectionGroup to it }
        }
    }
    return null
}

/**
 * Focus target for [slot]: the slot itself while it is still a free cell, else the tile that covers that cell, else the
 * tile of its section nearest to it. In move mode a section with no tiles is drawn as one slot: that one. Null when its
 * section is not drawn.
 */
internal fun findSlotTarget(groups: List<SectionGroup>, slot: SlotTarget): FocusTarget? {
    for ((groupIndex, sectionGroup) in groups.withIndex()) {
        if (sectionGroup.sectionId != slot.sectionId) continue
        val column = sectionGroup.group.columns.getOrNull(slot.column - sectionGroup.group.firstColumn) ?: continue
        if (column.slotRows and (1 shl slot.row) != 0) return FocusTarget(groupIndex, slot.key())
    }
    val nearest = nearestTile(groups, slot.sectionId) { tile ->
        maxOf(0, tile.column - slot.column, slot.column - (tile.column + tile.span - 1)) + tile.rowsFrom(slot.row)
    }
    return nearest ?: firstSlot(groups, slot.sectionId)
}

private fun firstSlot(groups: List<SectionGroup>, sectionId: String): FocusTarget? {
    for ((groupIndex, sectionGroup) in groups.withIndex()) {
        if (sectionGroup.sectionId != sectionId) continue
        val index = sectionGroup.group.columns.indexOfFirst { it.slotRows != 0 }
        if (index < 0) continue
        val row = sectionGroup.group.columns[index].slotRows.countTrailingZeroBits()
        return FocusTarget(groupIndex, slotKey(sectionId, sectionGroup.group.firstColumn + index, row))
    }
    return null
}

/**
 * Focus target for a removed tile: in its section as in [findSlotTarget]; when the section has nothing left, the tile
 * nearest to where it was in the next section that has tiles, or in the previous one when there is none after it. Null
 * only when there are no tiles at all.
 */
internal fun findTargetAfter(groups: List<SectionGroup>, gone: GoneFocus): FocusTarget? {
    findSlotTarget(groups, gone.cell)?.let { return it }
    val index = gone.sectionOrder.indexOf(gone.cell.sectionId)
    for (id in gone.sectionOrder.drop(index + 1)) {
        nearestTile(groups, id) { it.column + it.rowsFrom(gone.cell.row) }?.let { return it }
    }
    for (id in gone.sectionOrder.take(index.coerceAtLeast(0)).asReversed()) {
        val end = groups.filter { it.sectionId == id }.maxOfOrNull { it.group.firstColumn + it.group.columns.size } ?: continue
        nearestTile(groups, id) { end - (it.column + it.span) + it.rowsFrom(gone.cell.row) }?.let { return it }
    }
    // A section created since then.
    val first = groups.indexOfFirst { item -> item.group.columns.any { it.tiles.isNotEmpty() } }
    return if (first < 0) null else FocusTarget(first, groups[first].group.columns.first { it.tiles.isNotEmpty() }.tiles.first().item.key)
}

private fun PlacedTile.rowsFrom(other: Int): Int = maxOf(0, row - other, other - (row + rowSpan - 1))

/** The tile of section [sectionId] with the smallest [distance]; on a tie, the first one by column and row. */
private inline fun nearestTile(groups: List<SectionGroup>, sectionId: String, distance: (PlacedTile) -> Int): FocusTarget? {
    var nearest: FocusTarget? = null
    var best = Int.MAX_VALUE
    groups.forEachIndexed { groupIndex, sectionGroup ->
        if (sectionGroup.sectionId != sectionId) return@forEachIndexed
        for (column in sectionGroup.group.columns) {
            for (tile in column.tiles) {
                val current = distance(tile)
                if (current < best) {
                    best = current
                    nearest = FocusTarget(groupIndex, tile.item.key)
                }
            }
        }
    }
    return nearest
}

/**
 * Finds the tile for [focusedPackage]. If it is gone, picks the tile nearest to [position] (the saved
 * global column-major position). With no saved position, falls back to the first tile of the first
 * non-empty group. Returns null only when there are no tiles.
 */
internal fun findFocusTarget(
    groups: List<SectionGroup>,
    focusedPackage: String?,
    position: Int,
    cells: Int,
): FocusTarget? {
    if (focusedPackage != null) {
        groups.forEachIndexed { groupIndex, sectionGroup ->
            if (sectionGroup.group.columns.any { column -> column.tiles.any { it.item.key == focusedPackage } }) {
                return FocusTarget(groupIndex, focusedPackage)
            }
        }
    }
    if (position >= 0) {
        var nearestKey: String? = null
        var nearestGroup = -1
        var nearestDistance = Int.MAX_VALUE
        groups.forEachIndexed { groupIndex, sectionGroup ->
            for (column in sectionGroup.group.columns) {
                for (tile in column.tiles) {
                    val tilePosition = (sectionGroup.columnOffset + tile.column) * cells + tile.row
                    val distance = abs(tilePosition - position)
                    if (distance < nearestDistance) {
                        nearestDistance = distance
                        nearestKey = tile.item.key
                        nearestGroup = groupIndex
                    }
                }
            }
        }
        nearestKey?.let { return FocusTarget(nearestGroup, it) }
    }
    val firstIndex = groups.indexOfFirst { sectionGroup ->
        sectionGroup.group.columns.any { it.tiles.isNotEmpty() }
    }
    if (firstIndex < 0) return null
    val firstTile = groups[firstIndex].group.columns.first { it.tiles.isNotEmpty() }.tiles.first()
    return FocusTarget(firstIndex, firstTile.item.key)
}
