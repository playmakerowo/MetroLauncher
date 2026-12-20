package com.example.launchermetro.ui.tiles

import com.example.launchermetro.data.LauncherItem
import com.example.launchermetro.data.LauncherSection
import com.example.launchermetro.data.MAX_CELLS_PER_COLUMN
import com.example.launchermetro.data.MIN_CELLS_PER_COLUMN
import com.example.launchermetro.data.MoreAppsEntry
import com.example.launchermetro.data.TilePin

/** Where a move step leaves the tile: a cell of a section, counted from the section's top-left cell. */
internal class MoveStep(
    val sectionId: String,
    val column: Int,
    val row: Int,
    /** Size of the moving tile in cells, to be saved with its pin so a later size increase can be told from this drop. */
    val span: Int,
    val rowSpan: Int,
    /**
     * Every pin to save for this step, by section id and then item key, the moving tile included. It holds all the tiles
     * of the sections involved, so the layout drawn is this one now and after a restart. Save them in one update. The
     * stamps are 0: the store gives a new one to the pins that changed. "More apps" is in it only when it is the moving
     * tile or the user placed it before; otherwise it keeps floating to the next free cell.
     */
    val pins: Map<String, Map<String, TilePin>>,
    /** Pass it to the next [moveStep] of the same hold, so tiles passed over return to their places. */
    val start: MoveStart,
)

/** The layout when the tile [key] was picked up, and the sizes it was packed with. Every step is computed from it. */
internal class MoveStart(
    val key: String,
    val rows: Int,
    val clockCells: Int,
    val weekCells: Int,
    val sections: List<StartSection>,
) {
    /** False when something else changed meanwhile (an app was installed, a tile resized): the layout is taken again. */
    fun isFor(sections: List<LauncherSection>, key: String, rows: Int, clockCells: Int, weekCells: Int): Boolean {
        if (this.key != key || this.rows != rows || this.clockCells != clockCells || this.weekCells != weekCells) return false
        if (this.sections.size != sections.size) return false
        val home = moreAppsHome(sections)
        return sections.indices.all { index ->
            val start = this.sections[index]
            start.id == sections[index].id &&
                start.others(key).associate { it.item.key to it.span } ==
                sections[index].drawnItems(index == home).filter { it.key != key && !sections[index].floats(it) }
                    .associate { it.key to columnSpanOf(it, weekCells) }
        }
    }
}

/**
 * Slot columns of section [sectionId] while the tile of this start is held (R95): the columns the others used at pick-up plus
 * the tile's width (just its width for a section that had no other tile), and at least up to where the tile was picked up. Fixed
 * from pick-up to drop, so the slots never grow as the preview reaches the end; the limits of every move use the same number.
 */
internal fun MoveStart.slotColumns(sectionId: String): Int {
    val section = sections.firstOrNull { it.id == sectionId } ?: return 0
    val held = sections.firstNotNullOfOrNull { s -> s.tiles.firstOrNull { it.item.key == key } } ?: return 0
    val others = section.others(key).endColumn()
    val own = if (section.tiles.any { it.item.key == key }) held.column + held.span else 0
    return maxOf(if (others == 0) held.span else others + held.span, own)
}

/** True when section [sectionId] had no tile but the held one at pick-up (a floating "more apps" does not count). */
internal fun MoveStart.isEmpty(sectionId: String): Boolean = sections.firstOrNull { it.id == sectionId }?.others(key)?.isEmpty() == true

/**
 * What the grid draws as slots while [key] is held: [columns] by section id (see [slotColumns]) and the sections that were
 * [empty] at pick-up, which show only the cells the tile needs. Computed once, at pick-up, from the stored sections.
 */
internal class HeldSlots(val key: String, val columns: Map<String, Int>, val empty: Set<String>)

/** The [HeldSlots] for picking up [key] from [sections], or null when it is not on the grid. */
internal fun heldSlotsOf(
    sections: List<LauncherSection>,
    key: String,
    cellsPerColumn: Int,
    clockCells: Int,
    weekCells: Int,
): HeldSlots? {
    val origin = startOf(sections, key, rowsFor(cellsPerColumn), clockCells, weekCells, moreAppsHome(sections))
    if (origin.sections.none { s -> s.tiles.any { it.item.key == key } }) return null
    return HeldSlots(
        key = key,
        columns = sections.associate { it.id to origin.slotColumns(it.id) },
        empty = origin.sections.filter { it.others(key).isEmpty() }.mapTo(HashSet()) { it.id },
    )
}

/** True for "more apps" while the user has not placed it: it has no cell to keep. */
private fun LauncherSection.floats(item: LauncherItem): Boolean = item is MoreAppsEntry && item.key !in pins

/** The tiles of one section as drawn, without a floating "more apps" (unless it is the one picked up). */
internal class StartSection(val id: String, val tiles: List<PlacedTile>) {
    fun others(key: String): List<PlacedTile> = tiles.filter { it.item.key != key }
}

/** The rows the grid uses for the [cellsPerColumn] setting. */
private fun rowsFor(cellsPerColumn: Int): Int = cellsPerColumn.coerceIn(MIN_CELLS_PER_COLUMN, MAX_CELLS_PER_COLUMN)

private fun PlacedTile.toPin(): TilePin = TilePin(column, row, stamp = 0L, span = span, rowSpan = rowSpan)

private fun List<PlacedTile>.toPins(): Map<String, TilePin> = associate { it.item.key to it.toPin() }

/**
 * The cell one step away from where the tile [key] is drawn now, and the whole layout with the tile there. Exactly one
 * of [dColumn] and [dRow] is -1 or 1. Pure: the caller saves [MoveStep.pins].
 *
 * The layout is computed from [start], the one at pick-up (null on the first step of a hold), not from the last step:
 * the tile takes its cells, the tiles on them go to the nearest free place (see [displace]; the cells the moving tile
 * had at pick-up and that of a floating "more apps" are free), and every other tile keeps its cell. The section widens only when nothing fits.
 *
 * A section goes as far as the slots shown in move mode (see [PackedSection.extent]). UP and DOWN stay inside
 * the rows. RIGHT beyond the section goes to the first column of the next section, empty ones included; LEFT beyond its
 * first column goes to the end of the previous one, in the same row. Returns null when there is nowhere to go.
 */
internal fun moveStep(
    sections: List<LauncherSection>,
    key: String,
    dColumn: Int,
    dRow: Int,
    cellsPerColumn: Int,
    clockCells: Int,
    weekCells: Int,
    start: MoveStart? = null,
): MoveStep? {
    val rows = rowsFor(cellsPerColumn)
    val home = moreAppsHome(sections)
    fun pack(index: Int): PackedSection =
        packSection(sections[index].drawnItems(index == home), sections[index].pins, rows, clockCells, weekCells)

    // "More apps" is drawn only in its home section, whatever the other sections hold.
    val from = if (key == MoreAppsEntry.key) home else sections.indexOfFirst { s -> s.items.any { it.key == key } }
    if (from < 0) return null
    val packed = pack(from)
    val tile = packed.tile(key) ?: return null
    // The layout at pick-up decides how far the tile can go, fixed during the hold (see [HeldSlots]).
    val origin = start?.takeIf { it.isFor(sections, key, rows, clockCells, weekCells) }
        ?: startOf(sections, key, rows, clockCells, weekCells, home)

    var target = from
    var column = tile.column + dColumn
    var row = tile.row + dRow
    // A section that was empty at pick-up shows only the cells the tile needs: its top-left ones.
    val lastRow = if (origin.isEmpty(sections[from].id)) 0 else rows - tile.rowSpan
    if (row !in 0..lastRow) return null
    if (dColumn != 0 && column !in 0..origin.slotColumns(sections[from].id) - tile.span) {
        // Move mode shows every section, so every section is a target.
        target = from + dColumn
        if (target !in sections.indices) return null
        val targetPacked = pack(target)
        if (targetPacked.settledTiles.isEmpty()) {
            // Empty section, or only a floating "more apps": its single slot is the top-left cell; a larger tile expands from there.
            column = 0
            row = 0
        } else {
            // The grid has the same rows in every section, so the tile's row also fits there.
            column = if (dColumn > 0) 0 else (origin.slotColumns(sections[target].id) - tile.span).coerceAtLeast(0)
        }
    }

    return origin.placedAt(tile.copy(column = column, row = row), target, from)
}

/** The layout of [sections] now, to pick up the tile [key]. */
private fun startOf(sections: List<LauncherSection>, key: String, rows: Int, clockCells: Int, weekCells: Int, home: Int): MoveStart =
    MoveStart(key, rows, clockCells, weekCells, sections.mapIndexed { index, section ->
        val tiles = packSection(section.drawnItems(index == home), section.pins, rows, clockCells, weekCells).tiles
        StartSection(section.id, tiles.filter { it.item.key == key || !section.floats(it.item) })
    })

/**
 * The step that leaves the picked-up tile as [moved], in the section [target], computed from this start. [from] is the
 * section that holds it now. The sections the tile was in at pick-up, is in now and goes to are saved: the last one gets
 * the tile, the others their tiles as they were.
 */
private fun MoveStart.placedAt(moved: PlacedTile, target: Int, from: Int): MoveStep {
    val involved = sortedSetOf(from, target)
    sections.forEachIndexed { index, section ->
        if (section.tiles.any { it.item.key == key }) involved += index
    }
    return MoveStep(
        sectionId = sections[target].id,
        column = moved.column,
        row = moved.row,
        span = moved.span,
        rowSpan = moved.rowSpan,
        pins = involved.associate { index ->
            val section = sections[index]
            section.id to (if (index == target) section.with(moved, rows) else section.others(key)).toPins()
        },
        start = this,
    )
}

/**
 * The tile [key] put directly on the cell ([column], [row]) of the section [sectionId], by the same rule as [moveStep]:
 * computed from the layout at pick-up, which is [sections] itself, as nothing is saved during a touch drag (see
 * [TileDrag]). [start] only saves packing it again. The cell is limited to the rows and to the columns that a step can
 * reach. Null when the tile or the section does not exist.
 */
internal fun moveTo(
    sections: List<LauncherSection>,
    key: String,
    sectionId: String,
    column: Int,
    row: Int,
    cellsPerColumn: Int,
    clockCells: Int,
    weekCells: Int,
    start: MoveStart? = null,
): MoveStep? {
    val rows = rowsFor(cellsPerColumn)
    val target = sections.indexOfFirst { it.id == sectionId }
    if (target < 0) return null
    val origin = start ?: startOf(sections, key, rows, clockCells, weekCells, moreAppsHome(sections))
    val from = origin.sections.indexOfFirst { section -> section.tiles.any { it.item.key == key } }
    if (from < 0) return null
    val tile = origin.sections[from].tiles.first { it.item.key == key }
    // As the slots shown (see [HeldSlots]): the first empty column of the layout at pick-up, and the place it was picked up from.
    val lastColumn = (origin.slotColumns(sectionId) - tile.span).coerceAtLeast(0)
    val lastRow = if (origin.isEmpty(sectionId)) 0 else rows - tile.rowSpan
    val moved = tile.copy(column = column.coerceIn(0, lastColumn), row = row.coerceIn(0, lastRow))
    return origin.placedAt(moved, target, from)
}

/**
 * These sections as they will be once [pins] (see [MoveStep.pins]) are saved: the preview of a touch drag. The items that
 * change section go with their pins, and a "more apps" that the user never placed goes to the last section with items.
 */
internal fun List<LauncherSection>.withPins(pins: Map<String, Map<String, TilePin>>): List<LauncherSection> {
    val targets = HashMap<String, String>()
    for ((id, own) in pins) for (key in own.keys) targets[key] = id
    val arriving = HashMap<String, LauncherItem>()
    for (section in this) {
        for (item in section.items) if ((targets[item.key] ?: section.id) != section.id) arriving[item.key] = item
    }
    val placed = map { section ->
        val own = pins[section.id].orEmpty()
        if (own.isEmpty() && section.items.none { it.key in arriving }) return@map section
        val items = section.items.filter { (targets[it.key] ?: section.id) == section.id } +
            own.keys.mapNotNull { key -> arriving[key]?.takeIf { targets[key] == section.id } }
        section.copy(items = items, pins = section.pins.filterKeys { key -> (targets[key] ?: section.id) == section.id } + own)
    }
    if (placed.any { MoreAppsEntry.key in it.pins }) return placed
    val home = placed.indexOfLast { section -> section.items.any { it !is MoreAppsEntry } }.let { if (it < 0) placed.lastIndex else it }
    return placed.mapIndexed { index, section ->
        val has = section.items.any { it is MoreAppsEntry }
        when {
            has == (index == home) -> section
            has -> section.copy(items = section.items.filter { it !is MoreAppsEntry })
            else -> section.copy(items = section.items + MoreAppsEntry)
        }
    }
}

/** True when every tile of [pins] is in its section and cell, so they have been saved and published. */
internal fun List<LauncherSection>.have(pins: Map<String, Map<String, TilePin>>): Boolean = pins.all { (id, own) ->
    val saved = firstOrNull { it.id == id }?.pins.orEmpty()
    own.all { (key, pin) -> saved[key]?.copy(stamp = pin.stamp) == pin }
}

/** The tiles of this section with [moved] in its place and the tiles under it displaced. */
private fun StartSection.with(moved: PlacedTile, rows: Int): List<PlacedTile> {
    val layout = others(moved.item.key).toMutableList()
    val cells = SectionCells(rows, MIN_BAND_COLUMNS)
    layout.forEach(cells::occupy)
    val columns = maxOf(tiles.endColumn(), moved.column + moved.span)
    layout.replaceMoved(displace(cells, layout.toList(), moved, columns, widen = true).orEmpty())
    layout += moved
    return layout
}

/**
 * Pins that fix the section of the tile [key] as it is drawn now, in the format of [MoveStep.pins]. Save them right before
 * the size of [key] changes: the packer then moves only the neighbours in its way. Without them the tiles that have no
 * pin are packed again. A floating "more apps" is left out. Empty when the tile is not on the grid or the section is fixed already, so enlarging and then
 * reducing a tile gives back the same layout.
 */
internal fun sectionPins(
    sections: List<LauncherSection>,
    key: String,
    cellsPerColumn: Int,
    clockCells: Int,
    weekCells: Int,
): Map<String, Map<String, TilePin>> {
    val home = moreAppsHome(sections)
    val index = sections.indexOfFirst { s -> s.items.any { it.key == key } }
    if (index < 0) return emptyMap()
    val section = sections[index]
    val items = section.drawnItems(index == home)
    if (items.all { it.key in section.pins || section.floats(it) }) return emptyMap()
    val tiles = packSection(items, section.pins, rowsFor(cellsPerColumn), clockCells, weekCells).tiles
    return mapOf(section.id to tiles.filter { !section.floats(it.item) }.toPins())
}
