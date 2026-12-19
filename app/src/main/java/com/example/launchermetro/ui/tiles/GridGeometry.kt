package com.example.launchermetro.ui.tiles

import com.example.launchermetro.data.WEEK_CELLS_LARGE
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Sizes of the grid in pixels, rounded as the layout rounds them. [rows] is the number of cells per column. */
internal data class GridMetrics(val cell: Int, val gutter: Int, val sectionGap: Int, val rows: Int) {
    /** Distance between the starts of two neighbouring columns or rows. */
    val pitch: Int get() = cell + gutter
}

/** The lazy row's window, in pixels: its width and the content padding at both ends. */
internal class GridWindow(val width: Int, val padStart: Int, val padEnd: Int)

/** Place of a tile or slot in the whole content, in pixels. [left] counts from the first column, not from the window. */
internal class GridPlace(
    val sectionId: String,
    val column: Int,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
) {
    val right: Int get() = left + width
}

/**
 * Something the new layout does not draw but that must still be seen while a [TileMotion] runs: a removed tile or the title
 * of a section that is gone ([fades]: it stays in place and fades out), or a tile or title that slides off screen, where
 * the list does not compose it. [tile] is null for a title. [left] and [top] are its place in the content of the new
 * layout. [amount] is how visible it is at the start.
 */
internal class LayoutPiece(
    val key: String,
    val sectionId: String,
    val tile: PlacedTile?,
    val title: String?,
    val left: Int,
    val top: Int,
    val fades: Boolean,
    val amount: Float,
)

/** Key of a section's title and slots in a [TileMotion]. No item key starts like this. */
internal fun sectionMoveKey(sectionId: String): String = "section:$sectionId"

/**
 * Pixel positions of everything in the lazy row for one layout, on screen or not, computed as the layout does it (see
 * [SectionGroupLayout], which takes [extraWidth] from here). Pure. A scroll position here is the content x at the
 * start of the window after its padding, so a piece of content at x is drawn at `x - scroll + padStart`. [titleWidths]
 * has the width of each section's title, which makes a section wider when it is narrower than its title.
 */
internal class GridGeometry(
    private val groups: List<SectionGroup>,
    val metrics: GridMetrics,
    private val titleWidths: Map<String, Int>,
) {
    /** Left edge of every lazy item, and the right edge of its content, without the gap after a section. */
    private val lefts = IntArray(groups.size)
    private val rights = IntArray(groups.size)
    private val extras = IntArray(groups.size)
    private val total: Int

    /** Place of every tile by item key. */
    val places = HashMap<String, GridPlace>()

    /** Places of the slots asked for so far, by focus key. */
    private val slotPlaces = HashMap<String, GridPlace>()

    /** A section: its edges, its neighbours, and where the narrowest tile on each column ends (the column, if empty). */
    private class Bounds(val left: Int, val columnEnds: IntArray, val previous: Bounds?) {
        var right = left
        var next: Bounds? = null
    }

    private val sections = HashMap<String, Bounds>()

    /** How far the widest tile, scaled while it is held, reaches out of its place. The same for all, to keep it steady. */
    private val frameMargin: Int =
        ceil((WEEK_CELLS_LARGE * metrics.pitch - metrics.gutter) * (TILE_MOVING_SCALE - 1f) / 2f).toInt()

    init {
        var left = 0
        var end = 0
        var titleExcess = 0
        var section: Bounds? = null
        groups.forEachIndexed { index, item ->
            val columns = item.group.columns
            val cells = columns.size * metrics.pitch - metrics.gutter
            if (item.title != null) {
                val sectionWidth = (columns.size + item.columnsAfter) * metrics.pitch - metrics.gutter
                // A title is on the first item of its section.
                val bounds = Bounds(left, IntArray(columns.size + item.columnsAfter), section)
                section?.next = bounds
                section = bounds
                sections[item.sectionId] = bounds
                titleExcess = ((titleWidths[item.sectionId] ?: 0) - sectionWidth).coerceAtLeast(0)
            }
            if (groups.getOrNull(index + 1)?.sectionId != item.sectionId) extras[index] = titleExcess
            lefts[index] = left
            rights[index] = left + cells + extras[index]
            section?.right = rights[index]
            end = rights[index] + (if (item.endsSection) metrics.sectionGap else 0)
            for (column in columns) {
                for (tile in column.tiles) {
                    places[tile.item.key] = GridPlace(
                        sectionId = item.sectionId,
                        column = tile.column,
                        left = left + (tile.column - item.group.firstColumn) * metrics.pitch,
                        top = tile.row * metrics.pitch,
                        width = tile.span * metrics.pitch - metrics.gutter,
                        height = tile.rowSpan * metrics.pitch - metrics.gutter,
                    )
                }
            }
            left = end + metrics.gutter
        }
        total = end
        for (bounds in sections.values) bounds.columnEnds.fill(Int.MAX_VALUE)
        for (place in places.values) {
            val ends = sections.getValue(place.sectionId).columnEnds
            val span = (place.width + metrics.gutter) / metrics.pitch
            for (column in place.column until place.column + span) ends[column] = minOf(ends[column], place.right)
        }
        for (bounds in sections.values) {
            val ends = bounds.columnEnds
            for (column in ends.indices) if (ends[column] == Int.MAX_VALUE) ends[column] = bounds.left + column * metrics.pitch + metrics.cell
        }
    }

    /**
     * Empty width after the columns of item [index]: what the title of its section needs beyond all its columns. Only on
     * the last item, so the columns of a section always keep their distance.
     */
    fun extraWidth(index: Int): Int = extras.getOrElse(index) { 0 }

    /** Place of the tile, or of the slot, with focus key [key]. Null when it is not in this layout. */
    fun place(key: String): GridPlace? {
        places[key]?.let { return it }
        if (!key.startsWith(SLOT_KEY_PREFIX)) return null
        slotPlaces[key]?.let { return it }
        val row = key.substringAfterLast(':').toIntOrNull() ?: return null
        val rest = key.removePrefix(SLOT_KEY_PREFIX).substringBeforeLast(':')
        val column = rest.substringAfterLast(':').toIntOrNull() ?: return null
        val sectionId = rest.substringBeforeLast(':')
        val index = itemOf(sectionId, column)
        if (index < 0) return null
        return GridPlace(sectionId, column, columnLeft(index, column), row * metrics.pitch, metrics.cell, metrics.cell)
            .also { slotPlaces[key] = it }
    }

    /** True when the tile or slot [key] is completely on screen with the row at [scroll]. */
    fun isWhole(key: String, scroll: Int, window: GridWindow): Boolean {
        val place = place(key) ?: return false
        val left = place.left - scroll + window.padStart
        return left >= 0 && left + place.width <= window.width
    }

    /** Key of the tile at content position ([x], [y]), the latter from the top of the cells. Null on a free cell or a gap. */
    fun tileAt(x: Int, y: Int): String? {
        for ((key, place) in places) if (x in place.left until place.right && y in place.top until place.top + place.height) return key
        return null
    }

    /**
     * The cell for a dragged tile of [span] x [rowSpan] drawn with its top-left corner at content position ([left], [top]):
     * the one under its center, in the section under its center (between two sections, the nearest). [current] is the cell
     * it has now: it is kept until the tile is clearly nearer to another one ([DRAG_KEEP_FRACTION] of a cell away), so a
     * finger on a border does not make the layout go back and forth.
     */
    fun cellAt(span: Int, rowSpan: Int, left: Int, top: Int, current: SlotTarget): SlotTarget? {
        val keep = metrics.pitch * DRAG_KEEP_FRACTION
        val currentLeft = columnLeft(current.sectionId, current.column)
        if (currentLeft != null && abs(left - currentLeft) <= keep && abs(top - current.row * metrics.pitch) <= keep) return current
        val center = left + (span * metrics.pitch - metrics.gutter) / 2
        var sectionId: String? = null
        var section: Bounds? = null
        for (item in groups) {
            if (item.title == null) continue
            val bounds = sections.getValue(item.sectionId)
            val before = section
            if (before != null && center < (before.right + bounds.left) / 2) break
            sectionId = item.sectionId
            section = bounds
        }
        if (sectionId == null || section == null) return null
        return SlotTarget(
            sectionId = sectionId,
            column = ((left - section.left).toFloat() / metrics.pitch).roundToInt().coerceIn(0, (section.columnEnds.size - span).coerceAtLeast(0)),
            row = (top.toFloat() / metrics.pitch).roundToInt().coerceIn(0, metrics.rows - rowSpan),
        )
    }

    private fun itemOf(sectionId: String, column: Int): Int = groups.indexOfFirst {
        it.sectionId == sectionId && column - it.group.firstColumn in it.group.columns.indices
    }

    private fun columnLeft(index: Int, column: Int): Int = lefts[index] + (column - groups[index].group.firstColumn) * metrics.pitch

    /** Left edge of a column, also past the last one of the section. Null when the section is not drawn. */
    private fun columnLeft(sectionId: String, column: Int): Int? {
        val index = itemOf(sectionId, column)
        if (index >= 0) return columnLeft(index, column)
        val first = groups.indexOfFirst { it.sectionId == sectionId }
        return if (first < 0) null else columnLeft(first, column)
    }

    /** Scroll position of the list's "first visible item and offset". */
    fun scrollAt(index: Int, offset: Int): Int = (lefts.getOrNull(index) ?: 0) + offset

    /** The lazy item at scroll position [scroll], to ask the list for it with the offset `scroll - scrollAt(index, 0)`. */
    fun itemAt(scroll: Int): Int = lefts.indexOfLast { it <= scroll }.coerceAtLeast(0)

    fun maxScroll(window: GridWindow): Int = (total - (window.width - window.padStart - window.padEnd)).coerceAtLeast(0)

    /** True when the list has the same items, in the same places, as in [other]: nothing to compensate. */
    fun hasSameItems(other: GridGeometry): Boolean =
        lefts.contentEquals(other.lefts) && total == other.total && groups.indices.all { groups[it].key == other.groups[it].key }

    private fun tile(key: String): PlacedTile? = groups.firstNotNullOfOrNull { item ->
        item.group.columns.firstNotNullOfOrNull { column -> column.tiles.firstOrNull { it.item.key == key } }
    }

    /** True when every tile and section of [other] is at the same place with the same size, and nothing else is there. */
    fun hasSamePlaces(other: GridGeometry): Boolean =
        metrics == other.metrics && places.size == other.places.size && sections.size == other.sections.size &&
            sections.all { (id, bounds) -> other.sections[id]?.left == bounds.left } &&
            places.all { (key, place) ->
                val before = other.places[key]
                before != null && before.left == place.left && before.top == place.top &&
                    before.width == place.width && before.height == place.height
            }

    /** True when a tile of this layout is not in [new]. */
    fun losesTiles(new: GridGeometry): Boolean = places.keys.any { it !in new.places }

    /**
     * Calls [visit] for every tile and section (by [sectionMoveKey]) that is in both layouts, with the distance from its new
     * place on screen to its old one. [scrolled] is how much the scroll position changed with the layout.
     */
    inline fun forEachMove(new: GridGeometry, scrolled: Int, visit: (key: String, dx: Int, dy: Int) -> Unit) {
        for ((key, place) in new.places) {
            val before = places[key] ?: continue
            visit(key, before.left - place.left + scrolled, before.top - place.top)
        }
        for (id in new.sectionIds) {
            val before = sectionLeft(id) ?: continue
            visit(sectionMoveKey(id), before - new.sectionLeft(id)!! + scrolled, 0)
        }
    }

    val sectionIds: Set<String> get() = sections.keys

    fun sectionLeft(sectionId: String): Int? = sections[sectionId]?.left

    /**
     * The pieces of this layout to draw while it changes to [new] because tiles were removed. [position] is the new scroll
     * position. [offsetX] and [offsetY] tell how far from its place something is drawn now, by key. What was not on screen,
     * or was hidden because the right edge cut it, has no piece.
     */
    fun piecesLeft(
        new: GridGeometry,
        scrolled: Int,
        position: Int,
        window: GridWindow,
        offsetX: (key: String) -> Int,
        offsetY: (key: String) -> Int,
    ): List<LayoutPiece> {
        val pieces = ArrayList<LayoutPiece>()
        // From a place in this layout to the window, as drawn now.
        val toWindow = scrolled - position + window.padStart
        fun seen(left: Int, width: Int): Boolean =
            left + toWindow + width > 0 && left + toWindow + width * TILE_EDGE_HIDE_FRACTION <= window.width
        fun drawn(index: Int): Boolean =
            new.rights[index] - position + window.padStart > 0 && new.lefts[index] - position + window.padStart < window.width
        for ((key, place) in places) {
            if (!seen(place.left + offsetX(key), place.width)) continue
            val now = new.places[key]
            if (now == null) {
                val left = place.left + offsetX(key) + scrolled
                pieces += LayoutPiece(key, place.sectionId, tile(key), null, left, place.top + offsetY(key), fades = true, amount = 1f)
            } else if (!drawn(new.itemOf(now.sectionId, now.column))) {
                pieces += LayoutPiece(key, now.sectionId, new.tile(key), null, now.left, now.top, fades = false, amount = 1f)
            }
        }
        for ((id, bounds) in sections) {
            val key = sectionMoveKey(id)
            val title = groups.first { it.sectionId == id }.title
            if (!seen(bounds.left + offsetX(key), titleWidths[id] ?: 0)) continue
            val now = new.sectionLeft(id)
            if (now == null) {
                pieces += LayoutPiece(key, id, null, title, bounds.left + offsetX(key) + scrolled, 0, fades = true, amount = 1f)
            } else if (!drawn(new.itemOf(id, 0))) {
                pieces += LayoutPiece(key, id, null, title, now, 0, fades = false, amount = 1f)
            }
        }
        return pieces
    }

    /**
     * How much the scroll position must change with the layout [new] so nothing in use moves on screen. [scroll] is the
     * position in this layout. The column of the tile or slot [key] keeps its place. When that tile went to another
     * section, the section more to the left stays, so only what is on the right of a wider section moves. When it is not
     * on screen (the user scrolled away), the first visible column of its section stays, else the first visible one that
     * still exists.
     */
    fun anchorShift(new: GridGeometry, key: String?, scroll: Int, window: GridWindow): Int {
        val from = scroll - window.padStart
        val to = from + window.width
        fun shift(sectionId: String, column: Int): Int? {
            val before = columnLeft(sectionId, column) ?: return null
            return new.columnLeft(sectionId, column)?.minus(before)
        }
        val was = key?.let(::place)
        val now = key?.let(new::place)
        val sectionId = when {
            was == null -> null
            now == null || now.sectionId == was.sectionId -> was.sectionId
            else -> groups.first { it.sectionId == was.sectionId || it.sectionId == now.sectionId }.sectionId
        }
        if (was != null && was.sectionId == sectionId && was.right > from && was.left < to) {
            shift(sectionId, was.column)?.let { return it }
        }
        val visible = groups.indices.filter { rights[it] > from && lefts[it] < to }
        for (index in visible.filter { groups[it].sectionId == sectionId } + visible) {
            shift(groups[index].sectionId, groups[index].group.firstColumn)?.let { return it }
        }
        return 0
    }

    /**
     * The one resting position of section [sectionId]: its start at the row's start padding, so what follows it shows on
     * its right. Limited by the ends of the content. [NOT_PLACED] when the section is not drawn.
     */
    fun restOf(sectionId: String, window: GridWindow): Int =
        sections[sectionId]?.left?.coerceIn(0, maxScroll(window)) ?: NOT_PLACED

    /**
     * Where the row must be when the tile or slot [key] is in use and the row is at [scroll], or on its way there. It is
     * [scroll] itself when nothing has to move, and [NOT_PLACED] when [key] is not in this layout. Allocates nothing for
     * a tile.
     *
     * - [entering] its section from another one: the resting position of the section (see [restOf]). Only when the tile is
     *   not whole there, the nearest position that shows it with one column on each side.
     * - Inside a section that is whole at its resting position: nothing moves while the tile is whole on screen; if it is
     *   not (the user scrolled), back to the resting position.
     * - Inside a wider section: the nearest position that shows the tile and the next column on the side it moves to,
     *   [direction] (-1 left, 1 right, 0 neither: then nothing moves while the tile is whole).
     *
     * "Whole" includes the part of the focus frame that reaches out of the tile. The next column can be the one of the
     * next or previous section, and there is none at the ends of the content.
     */
    fun scrollToShow(key: String, entering: Boolean, direction: Int, scroll: Int, window: GridWindow): Int {
        val place = place(key) ?: return NOT_PLACED
        val section = sections.getValue(place.sectionId)
        val frame = minOf(frameMargin, window.padStart, window.padEnd)
        // From this position on, content that ends at x = 0 is clear of the right edge.
        val rightEdge = window.padStart + frame - window.width
        val tileLow = place.right + rightEdge
        val tileHigh = place.left + window.padStart - frame
        // A tile wider than the window shows its start.
        if (tileLow > tileHigh) return place.left.coerceIn(0, maxScroll(window))
        val rest = restOf(place.sectionId, window)
        var low: Int
        var high: Int
        if (entering) {
            if (rest in tileLow..tileHigh) return rest
            low = nextColumnEnd(place, section) + rightEdge
            high = previousColumnStart(place, section)
            // No room for both: the column before it at the left margin, as a tile that is not whole at rest is entered
            // from the right. That also shows the most of what follows.
            if (low > high) low = maxOf(tileLow, high)
        } else {
            val whole = scroll in tileLow..tileHigh
            if (section.right + rightEdge <= rest) return if (whole) scroll else rest
            if (whole && direction == 0) return scroll
            val toRight = direction > 0 || (direction == 0 && scroll < tileLow)
            low = if (toRight) nextColumnEnd(place, section) + rightEdge else tileLow
            high = if (toRight) place.left else previousColumnStart(place, section)
        }
        if (low > high) {
            // No room for the next column too: the tile alone.
            low = minOf(tileLow, place.left)
            high = place.left
        }
        return scroll.coerceIn(low, high).coerceIn(0, maxScroll(window))
    }

    /**
     * Right edge of what follows [place]: the narrowest tile on the next column, as a tile cut by the right edge is hidden
     * (see [TileEdge]), or the first column of the next section, which is shown when that column is whole.
     */
    private fun nextColumnEnd(place: GridPlace, section: Bounds): Int {
        val column = place.column + (place.width + metrics.gutter) / metrics.pitch
        if (column < section.columnEnds.size) return section.columnEnds[column]
        return section.next?.let { it.left + metrics.cell } ?: place.right
    }

    /** Left edge of the column before [place], or of the last column of the section before. */
    private fun previousColumnStart(place: GridPlace, section: Bounds): Int {
        if (place.column > 0) return place.left - metrics.pitch
        return section.previous?.let { it.left + (it.columnEnds.size - 1) * metrics.pitch } ?: place.left
    }

    companion object {
        const val NOT_PLACED = Int.MIN_VALUE
    }
}
