package com.example.launchermetro.ui.tiles

import androidx.compose.runtime.Immutable
import com.example.launchermetro.data.AppEntry
import com.example.launchermetro.data.CLOCK_CELLS_LARGE
import com.example.launchermetro.data.CalendarEntry
import com.example.launchermetro.data.ClockEntry
import com.example.launchermetro.data.LauncherItem
import com.example.launchermetro.data.LauncherSection
import com.example.launchermetro.data.MAX_CELLS_PER_COLUMN
import com.example.launchermetro.data.MIN_CELLS_PER_COLUMN
import com.example.launchermetro.data.MoreAppsEntry
import com.example.launchermetro.data.NetworkEntry
import com.example.launchermetro.data.RecentAppsEntry
import com.example.launchermetro.data.SimpleClockEntry
import com.example.launchermetro.data.SystemEntry
import com.example.launchermetro.data.TilePin
import com.example.launchermetro.data.WallpapersEntry
import com.example.launchermetro.data.WeeklyWeatherEntry
import kotlin.math.abs

/**
 * A tile placed on the grid. [row] is the first cell row it covers (0 = top) and [column] the first column.
 * It covers [span] columns and [rowSpan] rows, starting at that cell. [up] and [down] are its focus link keys
 * (see [withFocusLinks]).
 */
@Immutable
internal data class PlacedTile(
    val item: LauncherItem,
    val row: Int,
    val column: Int,
    val span: Int,
    val rowSpan: Int = 1,
    val up: String? = null,
    val down: String? = null,
)

/**
 * One rendered grid column: the tiles that start in it, sorted by row, and the number of cell rows in the
 * grid. Rows not covered by a tile are empty cells. [slotRows] has one bit per row (bit 0 = top) for the cells
 * drawn as available slots. It is 0 except in move mode.
 */
@Immutable
internal data class TileColumn(
    val tiles: List<PlacedTile>,
    val cellRows: Int,
    val slotRows: Int = 0,
) {
    /** True when the tile [key] starts in this column. */
    fun holds(key: String): Boolean = tiles.any { it.item.key == key }
}

/** Column span of an item: 2 for long tiles (wide apps, clock, accessories), 1 otherwise. */
internal fun columnSpanOf(item: LauncherItem, weekCells: Int): Int = when (item) {
    is AppEntry -> if (item.app.wide) LONG_TILE_SPAN else SHORT_TILE_SPAN
    is ClockEntry, is SystemEntry, is WallpapersEntry,
    is NetworkEntry, is SimpleClockEntry, is CalendarEntry, is RecentAppsEntry -> LONG_TILE_SPAN
    is WeeklyWeatherEntry -> weekCells
    else -> SHORT_TILE_SPAN
}

/** Row span of an item: the clock is 2 rows high when it is the 2x2 size, the calendar always, otherwise one row. */
private fun rowSpanOf(item: LauncherItem, clockCells: Int): Int = when {
    item is ClockEntry && clockCells == CLOCK_CELLS_LARGE -> CLOCK_SQUARE_ROW_SPAN
    item is CalendarEntry -> CALENDAR_ROW_SPAN
    else -> SHORT_TILE_SPAN
}

/**
 * Occupied cells of one section, open to the right. The section is a sequence of vertical bands, each
 * [bandWidth] columns wide and [rows] cells high. Band order is band by band, inside a band row by row, left
 * to right.
 */
internal class SectionCells(private val rows: Int, private val bandWidth: Int) {
    /** One flag per cell, column by column. Grows on demand; cells beyond it are free. */
    private var taken = BooleanArray(rows * bandWidth)

    fun isFree(column: Int, row: Int): Boolean {
        val index = column * rows + row
        return index >= taken.size || !taken[index]
    }

    /** True when a tile of [span] x [rowSpan] at ([column], [row]) is inside the rows and on free cells. */
    fun fits(column: Int, row: Int, span: Int, rowSpan: Int): Boolean {
        if (column < 0 || row < 0 || row + rowSpan > rows) return false
        for (c in column until column + span) {
            for (r in row until row + rowSpan) if (!isFree(c, r)) return false
        }
        return true
    }

    fun occupy(tile: PlacedTile) {
        val needed = (tile.column + tile.span) * rows
        if (needed > taken.size) taken = taken.copyOf(maxOf(needed, taken.size * 2))
        for (c in tile.column until tile.column + tile.span) {
            for (r in tile.row until tile.row + tile.rowSpan) taken[c * rows + r] = true
        }
    }

    /**
     * Places [item] in the first cell in band order where its whole span is free, without crossing a band
     * boundary. Always succeeds, because any tile fits in an empty band.
     */
    fun flow(item: LauncherItem, span: Int, rowSpan: Int): PlacedTile {
        var bandStart = 0
        while (true) {
            for (row in 0..rows - rowSpan) {
                for (column in bandStart..bandStart + bandWidth - span) {
                    if (fits(column, row, span, rowSpan)) {
                        return PlacedTile(item, row, column, span, rowSpan).also { occupy(it) }
                    }
                }
            }
            bandStart += bandWidth
        }
    }

    /**
     * Free place for [item] of [span] x [rowSpan] inside the first [columns] columns, for a tile that was enlarged from
     * [oldSpan] x [oldRowSpan] at ([oldColumn], [oldRow]); null when none fits. Best first: a place that covers the
     * old cell, then the nearest (empty columns plus rows between the old rectangle and the new one, as for LEFT and
     * RIGHT focus), then the same row, then to the left, then below, then above, then the leftmost and topmost.
     */
    fun nearestFit(
        item: LauncherItem,
        span: Int,
        rowSpan: Int,
        columns: Int,
        oldColumn: Int,
        oldRow: Int,
        oldSpan: Int,
        oldRowSpan: Int,
    ): PlacedTile? {
        val at = scan(span, rowSpan, columns, oldColumn, oldRow, oldSpan, oldRowSpan) { column, row ->
            fits(column, row, span, rowSpan)
        }
        if (at < 0) return null
        return PlacedTile(item, at and 0xFFFF, at ushr 16, span, rowSpan).also { occupy(it) }
    }

    /**
     * The best position for a tile of [span] x [rowSpan] inside the first [columns] columns that [accept] allows, as
     * `column shl 16 or row`, or -1. "Best" is the order of [nearestFit], relative to the old rectangle.
     */
    fun scan(
        span: Int,
        rowSpan: Int,
        columns: Int,
        oldColumn: Int,
        oldRow: Int,
        oldSpan: Int,
        oldRowSpan: Int,
        accept: (column: Int, row: Int) -> Boolean,
    ): Int {
        var best = -1
        var bestScore = Long.MAX_VALUE
        for (row in 0..rows - rowSpan) {
            for (column in 0..columns - span) {
                val covers = oldColumn in column until column + span && oldRow in row until row + rowSpan
                val columnGap = maxOf(0, column - (oldColumn + oldSpan), oldColumn - (column + span))
                val rowGap = maxOf(0, row - (oldRow + oldRowSpan), oldRow - (row + rowSpan))
                var score = if (covers) 0L else (columnGap + rowGap + 1).toLong()
                score = score * 2 + (if (row == oldRow) 0 else 1)
                score = score * 2 + (if (column < oldColumn) 0 else 1)
                score = score * 2 + (if (row > oldRow) 0 else 1)
                score = score * 4096 + column
                score = score * 64 + row
                if (score < bestScore && accept(column, row)) {
                    bestScore = score
                    best = (column shl 16) or row
                }
            }
        }
        return best
    }

    /**
     * Places [tile], whose own place is taken, on the nearest free cells where it fits, and returns it there. It looks
     * inside the first [columns] columns and, only when nothing fits there and [widen] is set, one column further at a
     * time. Null when it does not fit. Cost: columns moved plus [ROW_MOVE_COST] times the rows moved. Ties: fewest rows
     * moved (so the same row first), then to the right, then below.
     */
    fun settle(tile: PlacedTile, columns: Int, widen: Boolean): PlacedTile? {
        var limit = maxOf(columns, tile.span)
        while (true) {
            var best: PlacedTile? = null
            var bestScore = Int.MAX_VALUE
            for (row in 0..rows - tile.rowSpan) {
                for (column in 0..limit - tile.span) {
                    val rowsMoved = abs(row - tile.row)
                    val cost = abs(column - tile.column) + ROW_MOVE_COST * rowsMoved
                    var score = cost * SETTLE_ROW_BASE + rowsMoved
                    score = score * 2 + (if (column >= tile.column) 0 else 1)
                    score = score * 2 + (if (row >= tile.row) 0 else 1)
                    if (score < bestScore && fits(column, row, tile.span, tile.rowSpan)) {
                        bestScore = score
                        best = tile.copy(row = row, column = column)
                    }
                }
            }
            if (best != null) return best.also { occupy(it) }
            if (!widen) return null
            limit++
        }
    }

    /** Frees the cells of [tile]. */
    fun release(tile: PlacedTile) {
        for (c in tile.column until tile.column + tile.span) {
            for (r in tile.row until tile.row + tile.rowSpan) {
                val index = c * rows + r
                if (index < taken.size) taken[index] = false
            }
        }
    }

    /** An independent copy, to try a rearrangement without touching this one. */
    fun copy(): SectionCells = SectionCells(rows, bandWidth).also { it.taken = taken.copyOf() }

    /**
     * Places [item] (one cell) after the other tiles, where the user expects it: at the bottom of what exists.
     * 1. Band by band from the left, inside a band the cell after its last occupied one (rows top to bottom, left
     *    to right), if the band has such a cell. A tile that crosses a band boundary counts in both bands. So it only
     *    goes to a band further right when the bands before it are occupied down to their last cell.
     * 2. Otherwise the lowest free cell inside the [usedColumns], the first from the left in that row.
     * 3. Otherwise the first cell of a new band.
     * A section whose tiles all flowed has them in band order from the start, so this is the cell after the last one.
     */
    fun placeLast(item: LauncherItem, usedColumns: Int): PlacedTile {
        val bandCells = rows * bandWidth
        val bands = (usedColumns + bandWidth - 1) / bandWidth
        for (band in 0 until bands) {
            var last = -1
            for (row in 0 until rows) {
                for (offset in 0 until bandWidth) {
                    if (!isFree(band * bandWidth + offset, row)) last = row * bandWidth + offset
                }
            }
            if (last in 0 until bandCells - 1) {
                val next = last + 1
                return placeOne(item, band * bandWidth + next % bandWidth, next / bandWidth)
            }
        }
        for (row in rows - 1 downTo 0) {
            for (column in 0 until usedColumns) if (isFree(column, row)) return placeOne(item, column, row)
        }
        return placeOne(item, bands * bandWidth, 0)
    }

    private fun placeOne(item: LauncherItem, column: Int, row: Int): PlacedTile =
        PlacedTile(item, row, column, SHORT_TILE_SPAN).also { occupy(it) }
}

/** Columns up to the last one covered by a tile. */
internal fun List<PlacedTile>.endColumn(): Int = maxOfOrNull { it.column + it.span } ?: 0

/** The placed tiles of one section. */
internal class PackedSection(
    val tiles: List<PlacedTile>,
    private val rows: Int,
    private val cells: SectionCells,
    /** "More apps" has no place of its own here: it took the next free cell after all the others. */
    private val moreFloats: Boolean,
) {
    /** The tiles with a place of their own: all but a floating "more apps". */
    val settledTiles: List<PlacedTile> = if (moreFloats) tiles.filter { it.item !is MoreAppsEntry } else tiles

    /** Columns up to the last one covered by a tile. */
    val columnCount: Int = tiles.endColumn()

    fun tile(key: String): PlacedTile? = tiles.firstOrNull { it.item.key == key }

    /**
     * Columns a tile of [span] columns can be moved to while [movingKey] is the moving tile: the columns the other
     * tiles use plus [span] more free ones at the right end, and always up to where the moving tile is drawn now.
     * The extra width is based on the other tiles only, which keep their places during a move (a floating "more apps"
     * does not count, as it goes after the moving tile), so it does not grow
     * with every step; after a drop it is offered again. An empty section has exactly one column, so it shows a
     * single drop slot in move mode.
     */
    fun extent(movingKey: String, span: Int): Int {
        if (tiles.isEmpty()) return 1
        val drawnEnd = tile(movingKey)?.let { it.column + it.span } ?: 0
        val othersEnd = settledTiles.filter { it.item.key != movingKey }.endColumn()
        // With no other tile there is nothing to extend, so the moving tile gets one more tile's width beside it.
        val others = if (othersEnd == 0) span else othersEnd
        return maxOf(1, others + span, drawnEnd)
    }

    /** Free cells of a column, one bit per row. */
    fun freeRows(column: Int): Int {
        var free = 0
        for (row in 0 until rows) if (cells.isFree(column, row)) free = free or (1 shl row)
        return free
    }

    /** True when the section has no placed tiles. */
    fun isEmpty(): Boolean = tiles.isEmpty()
}

/** True when two tiles share a cell. */
private fun PlacedTile.intersects(other: PlacedTile): Boolean =
    column < other.column + other.span && other.column < column + span &&
        row < other.row + other.rowSpan && other.row < row + rowSpan

/** Order in which displaced tiles look for a new place: the largest first, then from the top left. */
private val DisplacedOrder: Comparator<PlacedTile> =
    compareBy({ -it.span * it.rowSpan }, { it.row }, { it.column })

/**
 * The one displacement rule, for a dropped tile and for a tile that grew: [tile] takes its cells, only the tiles of
 * [others] on those cells move, each to the nearest free place that fits it (see [SectionCells.settle]), and nothing
 * else changes. [cells] holds [others] and not [tile]; it is updated. Returns the displaced tiles at their new places,
 * or null when one does not fit inside [columns] and [widen] is not set ([cells] is then half done: pass a copy).
 */
internal fun displace(
    cells: SectionCells,
    others: List<PlacedTile>,
    tile: PlacedTile,
    columns: Int,
    widen: Boolean,
): List<PlacedTile>? {
    val hit = others.filter { it.intersects(tile) }.sortedWith(DisplacedOrder)
    hit.forEach(cells::release)
    cells.occupy(tile)
    return hit.map { cells.settle(it, columns, widen) ?: return null }
}

/** Puts every tile of [moved] in the place of the tile with the same key. */
internal fun MutableList<PlacedTile>.replaceMoved(moved: List<PlacedTile>) {
    for (tile in moved) this[indexOfFirst { it.item.key == tile.item.key }] = tile
}

/**
 * Places [item] of [span] x [rowSpan] inside the first [columns] columns, near its old rectangle [old], and returns it,
 * or null when it does not fit without widening. The cells of [old] are already free in [cells].
 * 1. A whole hole, the best by [SectionCells.scan].
 * 2. Otherwise the best position whose tiles (none of them in [fixed]) all find room inside the columns by the rule
 *    of [displace]. [placed] and [cells] are updated for the displaced tiles.
 */
private fun growInside(
    cells: SectionCells,
    placed: MutableList<PlacedTile>,
    fixed: Set<String>,
    item: LauncherItem,
    span: Int,
    rowSpan: Int,
    columns: Int,
    old: PlacedTile,
): PlacedTile? {
    cells.nearestFit(item, span, rowSpan, columns, old.column, old.row, old.span, old.rowSpan)?.let { return it }
    val others = placed.filter { it.item.key != item.key }
    val at = cells.scan(span, rowSpan, columns, old.column, old.row, old.span, old.rowSpan) { column, row ->
        val tile = PlacedTile(item, row, column, span, rowSpan)
        others.none { it.item.key in fixed && it.intersects(tile) } &&
            displace(cells.copy(), others, tile, columns, widen = false) != null
    }
    if (at < 0) return null
    val tile = PlacedTile(item, at and 0xFFFF, at ushr 16, span, rowSpan)
    placed.replaceMoved(displace(cells, others, tile, columns, widen = false).orEmpty())
    return tile
}

/**
 * Packs one section. A band is as wide as the widest tile of the section, and at least [MIN_BAND_COLUMNS].
 *
 * Tiles with a pin go first, to their own cell, the latest pin first. They may cross band boundaries. A pin that
 * does not fit (outside the rows, or over a later pin) puts its tile on the nearest free cells instead (see
 * [SectionCells.settle]), once the other pins are placed. A pin whose tile has grown since it was set (its recorded
 * size is smaller; a legacy pin without a size counts as grown when the tile is larger than 1x1 and overflows the other columns) is placed after all other tiles: the nearest
 * free place inside the columns the section had, else moving neighbours inside them (see [growInside]), and only when
 * that fails at its own cell with the section wider. The saved pins do not change, so reducing it restores the layout.
 * The other tiles then flow in list order around them, in vertical bands (as Windows 8 groups do): each takes
 * the first place where its span fits, first band first, inside a band row by row and left to right, then the
 * next band. They never cross a band boundary. Nothing falls back to a smaller size and nothing overlaps. The
 * "more apps" tile goes last, to the next free cell at the bottom of the existing tiles (see
 * [SectionCells.placeLast]), not after a tile that was dropped far to the right, unless it has a pin that fits: then
 * it is pinned like any other tile.
 * [bandWidthOverride] forces the band width (for an empty section shown as a 1-column move slot).
 */
internal fun packSection(
    items: List<LauncherItem>,
    pins: Map<String, TilePin>,
    rows: Int,
    clockCells: Int,
    weekCells: Int,
    bandWidthOverride: Int = 0,
    resolveGrown: Boolean = true,
): PackedSection {
    // "More apps" is a movable 1x1 tile only once the user has pinned it in this section. Before that, and when its
    // pin does not fit, it goes last (see [SectionCells.placeLast]).
    val more = items.firstOrNull { it is MoreAppsEntry }
    val movable = items.filter { it !is MoreAppsEntry }
    val bandWidth = if (bandWidthOverride > 0) {
        bandWidthOverride
    } else {
        maxOf(MIN_BAND_COLUMNS, movable.maxOfOrNull { columnSpanOf(it, weekCells) } ?: 0)
    }
    val cells = SectionCells(rows, bandWidth)
    val placed = ArrayList<PlacedTile>(items.size)

    val fixed = HashSet<String>()
    val grownTiles = ArrayList<PlacedTile>()
    val unfit = ArrayList<PlacedTile>()
    if (pins.isNotEmpty()) {
        val pinnable = if (more != null) movable + more else movable
        // Columns the other tiles use, for a tile that may have been enlarged. Packed without it, once.
        val othersEnd = HashMap<String, Int>()
        fun othersEnd(item: LauncherItem): Int = othersEnd.getOrPut(item.key) {
            packSection(items.filter { it.key != item.key }, pins, rows, clockCells, weekCells, resolveGrown = false).columnCount
        }
        for (item in pinnable.filter { it.key in pins }.sortedByDescending { pins.getValue(it.key).stamp }) {
            val pin = pins.getValue(item.key)
            val span = columnSpanOf(item, weekCells)
            val rowSpan = rowSpanOf(item, clockCells)
            // A pin that records its size shows whether the tile grew since. A legacy pin does not: a tile larger than
            // one cell whose pin makes the section wider is taken as grown (a 1x1 legacy pin is explicit).
            val grown = if (!resolveGrown) {
                false
            } else if (pin.span > 0 && pin.rowSpan > 0) {
                span > pin.span || rowSpan > pin.rowSpan
            } else {
                (span > 1 || rowSpan > 1) && pin.column + span > othersEnd(item)
            }
            if (grown) {
                // Keeps the size it had for now, so everything else lays out as before the change. See below.
                val oldSpan = if (pin.span > 0) pin.span else 1
                val oldRowSpan = if (pin.rowSpan > 0) pin.rowSpan else 1
                val old = PlacedTile(item, pin.row, pin.column, oldSpan, oldRowSpan)
                if (cells.fits(old.column, old.row, oldSpan, oldRowSpan)) {
                    cells.occupy(old)
                    placed += old
                }
                grownTiles += old
                fixed += item.key
                continue
            }
            val tile = PlacedTile(item, pin.row, pin.column, span, rowSpan)
            if (cells.fits(pin.column, pin.row, span, rowSpan)) {
                cells.occupy(tile)
                placed += tile
                fixed += item.key
            } else if (item !is MoreAppsEntry || pin.row < MAX_CELLS_PER_COLUMN) {
                unfit += tile
                fixed += item.key
            }
            // Else "more apps" with no chosen cell (a row below any grid): it goes last, like an unpinned one.
        }
        // Their cell is taken (an app shown again, fewer rows): the nearest free one, not the start of the section.
        for (tile in unfit) cells.settle(tile, placed.endColumn(), widen = true)?.let { placed += it }
    }
    for (item in movable) {
        if (item.key !in fixed) placed += cells.flow(item, columnSpanOf(item, weekCells), rowSpanOf(item, clockCells))
    }
    // Grown tiles and wide tiles at the edge look for room inside the columns the section already has.
    for (recorded in grownTiles) {
        val item = recorded.item
        // Another grown tile may have moved it meanwhile.
        val current = placed.firstOrNull { it.item.key == item.key }
        if (current != null) cells.release(current)
        placed.removeAll { it.item.key == item.key }
        val old = current ?: recorded
        val span = columnSpanOf(item, weekCells)
        val rowSpan = rowSpanOf(item, clockCells)
        val columns = maxOf(placed.endColumn(), old.column + old.span)
        val inside = growInside(cells, placed, emptySet(), item, span, rowSpan, columns, old)
        placed += inside ?: PlacedTile(item, old.row.coerceIn(0, rows - rowSpan), old.column, span, rowSpan).also { tile ->
            val wider = maxOf(columns, tile.column + tile.span)
            placed.replaceMoved(displace(cells, placed.toList(), tile, wider, widen = true).orEmpty())
        }
    }
    if (resolveGrown) {
        // A wide tile without a pin, alone at the right edge, would add a column. Its previous size is not stored, so
        // the rule looks only at the layout: if it fits inside the columns the other tiles use, with whole holes
        // first and then by moving unpinned neighbours, it goes there. Only such tiles can change, in list order.
        for (item in movable) {
            if (item.key in fixed) continue
            val span = columnSpanOf(item, weekCells)
            val rowSpan = rowSpanOf(item, clockCells)
            if (span == 1 && rowSpan == 1) continue
            val tile = placed.firstOrNull { it.item.key == item.key } ?: continue
            val end = placed.filter { it.item.key != item.key }.endColumn()
            if (tile.column + tile.span <= end) continue
            cells.release(tile)
            val fitted = growInside(cells, placed, fixed, item, span, rowSpan, end, tile)
            if (fitted == null) {
                cells.occupy(tile)
            } else {
                placed.removeAll { it.item.key == item.key }
                placed += fitted
            }
        }
    }
    // After everything else has its final place, so the result is the same once those places are saved as pins.
    val moreFloats = more != null && more.key !in fixed
    if (moreFloats) placed += cells.placeLast(MoreAppsEntry, placed.endColumn())
    return PackedSection(placed, rows, cells, moreFloats)
}

/**
 * Index of the section that draws the "more apps" tile: the one that holds it with a pin (the user moved it), else
 * the last non-empty one. No other section draws it, whatever its items hold.
 */
internal fun moreAppsHome(sections: List<LauncherSection>): Int {
    val moved = sections.indexOfFirst { MoreAppsEntry.key in it.pins && it.items.any { item -> item is MoreAppsEntry } }
    return if (moved >= 0) moved else sections.indexOfLast { it.items.isNotEmpty() }
}

/** The last section with something to draw, "more apps" only counting in its [home]. -1 when there is none. */
private fun lastDrawnSection(sections: List<LauncherSection>, home: Int): Int =
    sections.indices.lastOrNull { index -> sections[index].items.any { it !is MoreAppsEntry || index == home } } ?: -1

/** Items drawn in a section: the "more apps" tile is kept only in its [moreAppsHome] section ([hasMore]). */
internal fun LauncherSection.drawnItems(hasMore: Boolean): List<LauncherItem> =
    if (hasMore) items else items.filter { it !is MoreAppsEntry }

/** Columns rendered by one lazy item. A tile never crosses an item boundary. */
@Immutable
internal data class ColumnGroup(val firstColumn: Int, val columns: List<TileColumn>)

/**
 * Joins a column with the next one while a tile wider than one column starts in it. So a long tile and all
 * of its columns are one lazy item: when its start column scrolls out, the tile does not vanish while its
 * right half is still on screen. Chains of long tiles in adjacent columns form one larger item, which can be
 * wider than a band when a pinned tile crosses a boundary. An empty column that no tile covers is an item of its
 * own, with no tiles.
 */
internal fun groupColumns(columns: List<TileColumn>): List<ColumnGroup> {
    val groups = ArrayList<ColumnGroup>()
    var start = 0
    while (start < columns.size) {
        // The group ends at the last column covered by any tile that starts in the group, so a tile of any
        // width keeps all of its columns in one lazy item.
        var end = start
        var index = start
        while (index <= end) {
            for (tile in columns[index].tiles) end = maxOf(end, tile.column + tile.span - 1)
            index++
        }
        groups += ColumnGroup(firstColumn = start, columns = columns.subList(start, end + 1))
        start = end + 1
    }
    return groups
}

/**
 * One lazy item of the grid: a [ColumnGroup] of a section. It may have no tiles.
 * [key] is unique and follows the group's tiles when the group shifts (see [SectionPacker]). [title] is the section
 * name on the section's first group, otherwise null. [endsSection] is true on the last group of a section that is
 * followed by another section, so the gap after it is wider. [columnOffset] is the global column index of the
 * section's first column, used for the nearest-tile fallback across sections. [columnsAfter] is the number of
 * columns of the section to the right of a group with a [title], which may run over them; 0 without one.
 */
@Immutable
internal data class SectionGroup(
    val key: String,
    val sectionId: String,
    val group: ColumnGroup,
    val title: String?,
    val endsSection: Boolean,
    val columnOffset: Int,
    val columnsAfter: Int,
)

/** Sizes that the packing of every section depends on. */
private data class PackSizes(val rows: Int, val clockCells: Int, val weekCells: Int)

/** Mode key for edit mode with nothing held: no item has it, so every section lays out as for "held elsewhere". */
internal const val EDITING_IDLE = ""

/** Stands for the moving tile in the sections that do not hold it: they only need to know that there is one. */
private const val MOVING_ELSEWHERE = ""

/**
 * Packs the sections of the grid and remembers the last result, so a section whose inputs did not change returns
 * the same [ColumnGroup] instances and is not composed again. Plain fields, not state: [pack] is called in
 * composition, only when the layout may have changed.
 */
internal class SectionPacker {
    /** Last result of one section, with everything it was computed from. [movingKey] is as in [packGroups]. */
    private class Packed(
        val section: LauncherSection,
        val isLast: Boolean,
        val hasMore: Boolean,
        val sizes: PackSizes,
        val movingKey: String?,
        val movingSpan: Int,
        val reserved: Int,
        val emptyAtPickUp: Boolean,
        val movingRowSpan: Int,
        val columnCount: Int,
        val groups: List<SectionGroup>,
    ) {
        fun isFor(
            section: LauncherSection,
            isLast: Boolean,
            hasMore: Boolean,
            sizes: PackSizes,
            movingKey: String?,
            movingSpan: Int,
            reserved: Int,
            emptyAtPickUp: Boolean,
            movingRowSpan: Int,
        ): Boolean = this.isLast == isLast && this.hasMore == hasMore && this.movingKey == movingKey && this.movingSpan == movingSpan &&
            this.reserved == reserved && this.emptyAtPickUp == emptyAtPickUp && this.movingRowSpan == movingRowSpan &&
            this.sizes == sizes && this.section == section
    }

    private var packed: Map<String, Packed> = emptyMap()
    private var nextKey = 0

    /**
     * Packs each non-empty section on its own (own columns and own placement, see [packSection]), and returns its
     * column groups left to right. Sections with no drawable items are skipped, except in move mode where every
     * section is shown as a drop target. The "more apps" tile is drawn only in its home section: the one where the
     * user pinned it, else the last non-empty one, after its other tiles. Empty columns between tiles are kept; empty ones at the end are not returned.
     *
     * [movingKey] is the tile in move mode, [EDITING_IDLE] when edit mode is on with nothing held (the layout is the
     * same: no section holds a tile), or null. Only with it, every section also gets the empty columns at the
     * end that the tile can be moved to (as many as the tile spans, after the columns the other tiles use), and its
     * free cells are marked as slots ([TileColumn.slotRows]). An empty section in move mode renders as one 1x1 slot.
     */
    fun pack(
        sections: List<LauncherSection>,
        cellsPerColumn: Int,
        clockCells: Int,
        weekCells: Int,
        movingKey: String?,
        held: HeldSlots? = null,
    ): List<SectionGroup> {
        val sizes = PackSizes(cellsPerColumn, clockCells, weekCells)
        val result = ArrayList<SectionGroup>()
        val next = HashMap<String, Packed>()
        val home = moreAppsHome(sections)
        // The gap after a section depends on whether another section is drawn after it. In move mode every section is
        // drawn, empty ones included, so only the very last one has none; at rest it is the last with something.
        // It must not depend on the tiles, or the gap would jump when the moving tile enters or leaves a section.
        val lastShown = if (movingKey != null) sections.lastIndex else lastDrawnSection(sections, home)
        // Columns the moving tile needs; every section offers that much extra width at its right end.
        // With nothing held (edit mode idle, [movingKey] is [EDITING_IDLE]) no item matches: exactly one extra column.
        val movingSpan = if (movingKey == null) 0 else {
            sections.firstNotNullOfOrNull { s -> s.items.firstOrNull { it.key == movingKey } }
                ?.let { columnSpanOf(it, weekCells) } ?: SHORT_TILE_SPAN
        }
        val movingRowSpan = if (movingKey == null) 0 else {
            sections.firstNotNullOfOrNull { s -> s.items.firstOrNull { it.key == movingKey } }?.let { rowSpanOf(it, clockCells) } ?: SHORT_TILE_SPAN
        }
        // Fixed at pick-up (R95): while a tile is held, the slots of a section do not depend on the preview.
        val fixed = held?.takeIf { it.key == movingKey }
        var columnOffset = 0
        for ((index, section) in sections.withIndex()) {
            val isLast = index == lastShown
            val hasMore = index == home
            val hasDrawable = section.items.any { hasMore || it !is MoreAppsEntry }
            if (!hasDrawable && movingKey == null) continue
            val moving = when {
                movingKey == null -> null
                // "More apps" is held only by its home section, even when other sections list it too.
                movingKey == MoreAppsEntry.key -> if (hasMore) movingKey else MOVING_ELSEWHERE
                section.items.any { it.key == movingKey } -> movingKey
                else -> MOVING_ELSEWHERE
            }
            val old = packed[section.id]
            val reserved = fixed?.columns?.get(section.id) ?: 0
            val emptyAtPickUp = fixed != null && section.id in fixed.empty
            val current = if (old != null && old.isFor(section, isLast, hasMore, sizes, moving, movingSpan, reserved, emptyAtPickUp, movingRowSpan)) {
                old
            } else {
                packGroups(section, isLast, hasMore, sizes, moving, movingSpan, reserved, emptyAtPickUp, movingRowSpan, old?.groups.orEmpty())
            }
            next[section.id] = current
            for (group in current.groups) {
                result += if (group.columnOffset == columnOffset) group else group.copy(columnOffset = columnOffset)
            }
            columnOffset += current.columnCount
        }
        packed = next
        return result
    }

    private fun packGroups(
        section: LauncherSection,
        isLast: Boolean,
        hasMore: Boolean,
        sizes: PackSizes,
        movingKey: String?,
        movingSpan: Int,
        reserved: Int,
        emptyAtPickUp: Boolean,
        movingRowSpan: Int,
        oldGroups: List<SectionGroup>,
    ): Packed {
        val items = section.drawnItems(hasMore)
        val layout = packSection(
            items = items,
            pins = section.pins,
            rows = sizes.rows,
            clockCells = sizes.clockCells,
            weekCells = sizes.weekCells,
            bandWidthOverride = if (movingKey != null && items.isEmpty()) 1 else 0,
        )
        // With a fixed reservation (a tile is held): it, or where the tile is drawn now if that is further. Else one extra column.
        val slotColumns = when {
            movingKey == null -> 0
            reserved > 0 -> maxOf(reserved, layout.tile(movingKey)?.let { it.column + it.span } ?: 0)
            else -> layout.extent(movingKey, movingSpan)
        }
        // A section that was empty at pick-up shows only the cells the held tile needs.
        val heldRows = (1 shl minOf(movingRowSpan, sizes.rows)) - 1
        val tilesByColumn = withFocusLinks(layout.tiles).groupBy { it.column }
        val columns = List(maxOf(layout.columnCount, slotColumns)) { column ->
            // REQ-2: an empty section in move mode shows exactly one 1x1 slot at the top-left cell.
            val slotRows = when {
                layout.isEmpty() && movingKey != null && column == 0 && reserved == 0 -> 1
                column < slotColumns -> if (emptyAtPickUp) layout.freeRows(column) and heldRows else layout.freeRows(column)
                else -> 0
            }
            TileColumn(
                tiles = tilesByColumn[column].orEmpty().sortedBy { it.row },
                cellRows = sizes.rows,
                slotRows = slotRows,
            )
        }
        val groups = groupColumns(columns)
        val keys = keysFor(section.id, groups, oldGroups, movingKey)
        return Packed(
            section = section,
            isLast = isLast,
            hasMore = hasMore,
            sizes = sizes,
            movingKey = movingKey,
            movingSpan = movingSpan,
            reserved = reserved,
            emptyAtPickUp = emptyAtPickUp,
            movingRowSpan = movingRowSpan,
            columnCount = columns.size,
            groups = groups.mapIndexed { index, group ->
                SectionGroup(
                    key = keys[index],
                    sectionId = section.id,
                    group = group,
                    title = if (index == 0) section.name else null,
                    endsSection = index == groups.lastIndex && !isLast,
                    columnOffset = 0,
                    columnsAfter = if (index == 0) columns.size - group.columns.size else 0,
                )
            },
        )
    }

    /**
     * Keys for the new [groups] of a section. A group takes the key of the old group its tiles were in, so a group
     * that only shifts keeps its lazy item and its tiles. The moving tile counts last: the tiles it leaves behind
     * keep the key. A group with no tiles takes the key of the old one with no tiles in the same column. The other
     * groups get a new key.
     */
    private fun keysFor(
        sectionId: String,
        groups: List<ColumnGroup>,
        oldGroups: List<SectionGroup>,
        movingKey: String?,
    ): List<String> {
        val oldKeys = HashMap<String, String>()
        val oldEmpty = LinkedHashMap<Int, String>()
        for (old in oldGroups) {
            val tiles = old.group.columns.flatMap { it.tiles }
            for (tile in tiles) oldKeys[tile.item.key] = old.key
            if (tiles.isEmpty()) oldEmpty[old.group.firstColumn] = old.key
        }
        val free = oldGroups.mapTo(HashSet()) { it.key }
        val keys = arrayOfNulls<String>(groups.size)
        groups.forEachIndexed { index, group ->
            keys[index] = group.columns.firstNotNullOfOrNull { column ->
                column.tiles.firstNotNullOfOrNull { tile ->
                    oldKeys[tile.item.key]?.takeIf { tile.item.key != movingKey && it in free }
                }
            }?.also { free -= it }
        }
        val movingOldKey = movingKey?.let { oldKeys[it] }
        groups.forEachIndexed { index, group ->
            if (keys[index] != null) return@forEachIndexed
            val isEmpty = group.columns.all { it.tiles.isEmpty() }
            val reused = if (isEmpty) {
                oldEmpty.remove(group.firstColumn)
            } else {
                movingOldKey?.takeIf { old -> old in free && group.columns.any { it.holds(movingKey) } }
            }
            if (reused != null) {
                free -= reused
                keys[index] = reused
            }
        }
        return keys.map { it ?: "$sectionId:${nextKey++}" }
    }
}
