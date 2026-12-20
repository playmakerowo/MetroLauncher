package com.example.launchermetro.ui.tiles

import androidx.compose.runtime.Immutable
import com.example.launchermetro.data.CLOCK_CELLS_LARGE
import com.example.launchermetro.data.CalendarEntry
import com.example.launchermetro.data.ClockEntry
import com.example.launchermetro.data.LauncherItem
import com.example.launchermetro.data.LauncherSection
import com.example.launchermetro.data.MoreAppsEntry
import com.example.launchermetro.data.PortraitLayout
import com.example.launchermetro.data.PortraitPin
import kotlin.math.abs

/** A tile of the portrait grid: first cell ([row], [column]) and size. */
@Immutable
internal data class PortraitTile(
    val item: LauncherItem,
    val row: Int,
    val column: Int,
    val span: Int,
    val rowSpan: Int,
)

/**
 * Rows of tiles that must share one lazy item: a tile that covers several rows keeps every row it covers in the same
 * item, so it never leaves composition while part of it is on screen. [firstRow] and [endRow] (exclusive) are section rows.
 * Rows that no tile covers belong to the group below them, so they keep their height.
 */
@Immutable
internal data class PortraitGroup(
    val key: String,
    val sectionId: String,
    /** Section name on the first group of a section, otherwise null. */
    val title: String?,
    val tiles: List<PortraitTile>,
    val firstRow: Int,
    val endRow: Int,
    /** True on the last group of a section that another section follows: the gap after it is wider. */
    val endsSection: Boolean,
    /** Free cells drawn as slots, only in edit mode (see [packPortrait]). Section rows. */
    val slots: List<PortraitSlot> = emptyList(),
) {
    val rows: Int get() = endRow - firstRow
}

/** A free cell of a section, in section columns and rows. */
@Immutable
internal data class PortraitSlot(val column: Int, val row: Int)

/** The cells of rows [firstRow] until [endRow] that no tile of [tiles] covers, on [columns] columns. */
internal fun freePortraitCells(tiles: List<PortraitTile>, firstRow: Int, endRow: Int, columns: Int): List<PortraitSlot> {
    val taken = HashSet<Long>()
    for (tile in tiles) {
        for (r in tile.row until tile.row + tile.rowSpan) for (c in tile.column until tile.column + tile.span) taken += r.toLong() * columns + c
    }
    val free = ArrayList<PortraitSlot>()
    for (row in firstRow until endRow) for (column in 0 until columns) if (row.toLong() * columns + column !in taken) free += PortraitSlot(column, row)
    return free
}

/** Occupied cells of one section, [columns] wide and as tall as needed. */
internal class PortraitCells(private val columns: Int) {
    private var taken = BooleanArray(columns * INITIAL_ROWS)

    /** Rows up to the last occupied one (exclusive). */
    var usedRows = 0
        private set

    private fun isFree(column: Int, row: Int): Boolean {
        val index = row * columns + column
        return index >= taken.size || !taken[index]
    }

    fun fits(column: Int, row: Int, span: Int, rowSpan: Int): Boolean {
        if (column < 0 || row < 0 || column + span > columns) return false
        for (r in row until row + rowSpan) for (c in column until column + span) if (!isFree(c, r)) return false
        return true
    }

    fun occupy(tile: PortraitTile) {
        val needed = (tile.row + tile.rowSpan) * columns
        if (needed > taken.size) taken = taken.copyOf(maxOf(needed, taken.size * 2))
        for (r in tile.row until tile.row + tile.rowSpan) for (c in tile.column until tile.column + tile.span) taken[r * columns + c] = true
        usedRows = maxOf(usedRows, tile.row + tile.rowSpan)
    }

    /** First free place top to bottom, left to right, where the whole tile fits. Always found: rows are unlimited. */
    fun place(item: LauncherItem, span: Int, rowSpan: Int): PortraitTile {
        var row = 0
        while (true) {
            for (column in 0..columns - span) {
                if (fits(column, row, span, rowSpan)) return PortraitTile(item, row, column, span, rowSpan).also { occupy(it) }
            }
            row++
        }
    }

    /**
     * The free place nearest to [tile]'s own cell where it fits, and the tile there. Cost: columns moved plus [ROW_MOVE_COST]
     * times the rows moved. Ties: fewest rows moved (the same row first), then to the right, then below.
     */
    fun nearest(tile: PortraitTile): PortraitTile {
        var best: PortraitTile? = null
        var bestScore = Int.MAX_VALUE
        for (row in 0..usedRows) {
            for (column in 0..columns - tile.span) {
                val rowsMoved = abs(row - tile.row)
                var score = (abs(column - tile.column) + ROW_MOVE_COST * rowsMoved) * SETTLE_ROW_BASE + rowsMoved
                score = score * 2 + (if (column >= tile.column) 0 else 1)
                score = score * 2 + (if (row >= tile.row) 0 else 1)
                if (score < bestScore && fits(column, row, tile.span, tile.rowSpan)) {
                    bestScore = score
                    best = tile.copy(row = row, column = column)
                }
            }
        }
        // Row [usedRows] is always free, so a place exists.
        return (best ?: tile.copy(row = usedRows)).also { occupy(it) }
    }

    private companion object {
        const val INITIAL_ROWS = 16
    }
}

/** Width of an item in portrait: its landscape span, never more than the columns there are. */
private fun portraitSpan(item: LauncherItem, weekCells: Int, columns: Int): Int =
    columnSpanOf(item, weekCells).coerceIn(SHORT_TILE_SPAN, columns)

private fun portraitRowSpan(item: LauncherItem, clockCells: Int): Int = when {
    item is ClockEntry && clockCells == CLOCK_CELLS_LARGE -> CLOCK_SQUARE_ROW_SPAN
    item is CalendarEntry -> CALENDAR_ROW_SPAN
    else -> SHORT_TILE_SPAN
}

/**
 * Items of [section] in the order the landscape grid shows them: its own packing (pins included) read by column, then
 * row. The pins are only read. [hasMore] tells whether "more apps" is drawn here.
 */
internal fun landscapeOrder(section: LauncherSection, hasMore: Boolean, rows: Int, clockCells: Int, weekCells: Int): List<LauncherItem> {
    val items = section.drawnItems(hasMore)
    if (items.isEmpty()) return emptyList()
    val packed = packSection(items, section.pins, rows, clockCells, weekCells)
    return packed.tiles.sortedWith(compareBy({ it.column }, { it.row })).map { it.item }
}

/**
 * Items of [section] in the order portrait packs them when it has no layout of its own for the column count: with an old
 * [LauncherSection.portraitOrder], the items it lists, in its order, then the others in their landscape order, "more apps" last
 * unless the list has it. Without one: the landscape order. Only drawn items count.
 */
internal fun portraitSequence(section: LauncherSection, hasMore: Boolean, rows: Int, clockCells: Int, weekCells: Int): List<LauncherItem> {
    val saved = section.portraitOrder
    if (saved.isEmpty()) return landscapeOrder(section, hasMore, rows, clockCells, weekCells)
    val items = section.drawnItems(hasMore)
    val byKey = items.associateBy { it.key }
    val listed = saved.mapNotNull { byKey[it] }.distinctBy { it.key }
    if (listed.size == items.size) return listed
    val listedKeys = listed.mapTo(HashSet()) { it.key }
    return listed + unlisted(landscapeOrder(section, hasMore, rows, clockCells, weekCells), listedKeys)
}

/** [ordered] without the items of [skip], "more apps" last. */
private fun unlisted(ordered: List<LauncherItem>, skip: Set<String>): List<LauncherItem> {
    val rest = ordered.filter { it.key !in skip }
    return rest.filter { it !is MoreAppsEntry } + rest.filter { it is MoreAppsEntry }
}

/**
 * Packs [items] into [columns] columns, each at the first free place top to bottom, left to right, so no hole is left that a
 * later tile of that size could fill. Deterministic: the same items always give the same places.
 */
internal fun packPortraitItems(items: List<LauncherItem>, clockCells: Int, weekCells: Int, columns: Int): List<PortraitTile> {
    val cells = PortraitCells(columns)
    return items.map { cells.place(it, portraitSpan(it, weekCells, columns), portraitRowSpan(it, clockCells)) }
}

/**
 * Places the items of a section that has a layout saved for this column count: each tile goes to its pin and holes stay
 * holes. A tile that no longer fits the width is moved left until it does; on overlap the larger tile keeps its cell and the other
 * goes to the nearest free place. Tiles with no pin take the first free place, "more apps" last.
 */
private fun packPinned(
    items: List<LauncherItem>,
    pins: Map<String, PortraitPin>,
    columns: Int,
    clockCells: Int,
    weekCells: Int,
    unpinned: List<LauncherItem>,
): List<PortraitTile> {
    val cells = PortraitCells(columns)
    val wanted = items.mapNotNull { item ->
        val pin = pins[item.key] ?: return@mapNotNull null
        val span = portraitSpan(item, weekCells, columns)
        PortraitTile(item, pin.row.coerceAtLeast(0), pin.column.coerceIn(0, columns - span), span, portraitRowSpan(item, clockCells))
    }.sortedWith(compareBy({ -(it.span * it.rowSpan) }, { it.row }, { it.column }))
    val placed = ArrayList<PortraitTile>(items.size)
    val displaced = ArrayList<PortraitTile>()
    for (tile in wanted) {
        if (cells.fits(tile.column, tile.row, tile.span, tile.rowSpan)) {
            cells.occupy(tile)
            placed += tile
        } else {
            displaced += tile
        }
    }
    for (tile in displaced) placed += cells.nearest(tile)
    for (item in unpinned) placed += cells.place(item, portraitSpan(item, weekCells, columns), portraitRowSpan(item, clockCells))
    return placed
}

/**
 * Where one section's tiles are in portrait with [columns] columns.
 * - A layout saved for these columns: free placement (see [packPinned]).
 * - A layout saved for other columns: its tiles read by row, then column, packed densely, then the rest.
 * - No layout: the order of [portraitSequence], packed densely.
 */
internal fun packPortraitSection(
    section: LauncherSection,
    hasMore: Boolean,
    rows: Int,
    clockCells: Int,
    weekCells: Int,
    columns: Int,
): List<PortraitTile> {
    val items = section.drawnItems(hasMore)
    if (items.isEmpty()) return emptyList()
    val layout = section.portraitLayout
    return when {
        layout == null -> packPortraitItems(portraitSequence(section, hasMore, rows, clockCells, weekCells), clockCells, weekCells, columns)
        layout.columns != columns -> {
            val pinned = items.filter { it.key in layout.pins }.sortedWith(
                compareBy({ layout.pins.getValue(it.key).row }, { layout.pins.getValue(it.key).column }),
            )
            val rest = unlisted(landscapeOrder(section, hasMore, rows, clockCells, weekCells), pinned.mapTo(HashSet()) { it.key })
            packPortraitItems(pinned + rest, clockCells, weekCells, columns)
        }
        else -> {
            val skip = items.filter { it.key in layout.pins }.mapTo(HashSet()) { it.key }
            packPinned(items, layout.pins, columns, clockCells, weekCells, unlisted(landscapeOrder(section, hasMore, rows, clockCells, weekCells), skip))
        }
    }
}

/**
 * Splits placed tiles into lazy items (see [PortraitGroup]): a group starts at a row that no earlier tile still covers
 * and ends after the last row covered by the tiles that start in it.
 */
internal fun groupPortraitRows(tiles: List<PortraitTile>): List<List<PortraitTile>> {
    val byRow = tiles.sortedWith(compareBy({ it.row }, { it.column }))
    val groups = ArrayList<List<PortraitTile>>()
    var current = ArrayList<PortraitTile>()
    var end = 0
    for (tile in byRow) {
        if (current.isNotEmpty() && tile.row >= end) {
            groups += current
            current = ArrayList()
        }
        current += tile
        end = maxOf(end, tile.row + tile.rowSpan)
    }
    if (current.isNotEmpty()) groups += current
    return groups
}

/**
 * The lazy items of the portrait grid, sections in display order. Empty sections are skipped, unless [includeEmpty]: then
 * each one is a group with no tiles, and every section ends with empty rows, all their cells slots. Normally that is one row
 * ([extraRows]). While a tile is held, [reserved] has the total rows of each section (by id: the rows its pick-up layout uses without
 * the held tile plus the tile's height), fixed during the drag, so every slot is a place the tile can be dropped on; a section
 * never has fewer rows than its tiles need. "More apps" is drawn only in its [home] section (an index into [sections]), as in
 * landscape. Never writes pins.
 */
internal fun packPortrait(
    sections: List<LauncherSection>,
    rows: Int,
    clockCells: Int,
    weekCells: Int,
    columns: Int,
    includeEmpty: Boolean = false,
    home: Int = moreAppsHome(sections),
    extraRows: Int = 1,
    reserved: Map<String, Int>? = null,
): List<PortraitGroup> {
    val drawn = sections.withIndex().filter { (index, section) -> includeEmpty || section.drawnItems(index == home).isNotEmpty() }
    val result = ArrayList<PortraitGroup>()
    for ((position, indexed) in drawn.withIndex()) {
        val (index, section) = indexed
        val ends = position != drawn.lastIndex
        val tiles = packPortraitSection(section, index == home, rows, clockCells, weekCells, columns)
        if (tiles.isEmpty()) {
            val total = maxOf(extraRows, reserved?.get(section.id) ?: 0)
            val slots = if (includeEmpty) freePortraitCells(emptyList(), 0, total, columns) else emptyList()
            result += PortraitGroup("${section.id}/empty", section.id, section.name, emptyList(), 0, total, ends, slots)
            continue
        }
        val grouped = groupPortraitRows(tiles)
        // Rows that no tile covers go to the group below them, so the first group starts at the section's first row.
        var cursor = 0
        grouped.forEachIndexed { groupIndex, group ->
            val covered = group.maxOf { it.row + it.rowSpan }
            val end = when {
                !includeEmpty || groupIndex != grouped.lastIndex -> covered
                reserved != null -> maxOf(covered, reserved[section.id] ?: covered)
                else -> covered + extraRows
            }
            result += PortraitGroup(
                key = "${section.id}/${group.first().item.key}",
                sectionId = section.id,
                title = if (groupIndex == 0) section.name else null,
                tiles = group,
                firstRow = cursor,
                endRow = end,
                endsSection = groupIndex == grouped.lastIndex && ends,
                slots = if (includeEmpty) freePortraitCells(group, cursor, end, columns) else emptyList(),
            )
            cursor = covered
        }
    }
    return result
}

/** The layout of a section that [tiles] stand for: every tile pinned where it is. */
internal fun portraitLayoutOf(tiles: List<PortraitTile>, columns: Int): PortraitLayout =
    PortraitLayout(columns, tiles.associate { it.item.key to PortraitPin(it.column, it.row) })

/**
 * Lays [tile] on its cell among [others] (the tiles of a section without it). Only the tiles it overlaps move, each to the
 * nearest free place (see [PortraitCells.nearest]); the cell the dragged tile left is free in [others], so equal sizes swap.
 * Returns the whole section: [others] with the displaced ones moved, and [tile].
 */
internal fun placePortraitTile(others: List<PortraitTile>, tile: PortraitTile, columns: Int): List<PortraitTile> {
    val hit = others.filter { it.overlaps(tile) }.sortedWith(compareBy({ -(it.span * it.rowSpan) }, { it.row }, { it.column }))
    val cells = PortraitCells(columns)
    cells.occupy(tile)
    for (other in others) if (other !in hit) cells.occupy(other)
    val moved = hit.map { cells.nearest(it) }
    return others.filter { it !in hit } + moved + tile
}

private fun PortraitTile.overlaps(other: PortraitTile): Boolean =
    column < other.column + other.span && other.column < column + span && row < other.row + other.rowSpan && other.row < row + rowSpan

/**
 * A drag in progress: [item] is on its way to section [sectionId]. [layouts] has the full portrait layout, by section id, of
 * every section it changes: the one it leaves (with a hole where it was) and the one it enters (the same one when it only moves
 * inside it). What is saved on release is exactly this.
 */
internal class PortraitPreview(val item: LauncherItem, val sectionId: String, val layouts: Map<String, PortraitLayout>) {
    val key: String get() = item.key
}

/** The sections as they look with [preview] applied: the item in its new section, and the new layouts. */
internal fun List<LauncherSection>.withPortraitPreview(preview: PortraitPreview): List<LauncherSection> = map { section ->
    val layout = preview.layouts[section.id]
    val has = section.items.any { it.key == preview.key }
    when {
        section.id == preview.sectionId -> section.copy(
            items = if (has) section.items else section.items + preview.item,
            portraitLayout = layout ?: section.portraitLayout,
        )
        has -> section.copy(items = section.items.filter { it.key != preview.key }, portraitLayout = layout ?: section.portraitLayout)
        else -> section
    }
}
