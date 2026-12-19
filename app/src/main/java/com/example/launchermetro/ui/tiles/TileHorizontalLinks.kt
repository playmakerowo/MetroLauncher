package com.example.launchermetro.ui.tiles

import androidx.compose.runtime.Immutable

/** Target of a focus press: its item [key] and the index of the lazy item (group) that holds it. */
@Immutable
internal class HorizontalLink(val key: String, val groupIndex: Int)

/**
 * Focus targets of every tile or slot, by item key: LEFT and RIGHT over all sections, UP and DOWN from the section's
 * own links or, with focusable slots, from the nearest cell in that direction. A tile with no entry has nothing in
 * that direction: the key keeps its default behavior (UP to the top bar, LEFT/RIGHT at the outer edges), while DOWN
 * stays in the grid.
 */
@Immutable
internal class HorizontalLinks(
    val left: Map<String, HorizontalLink>,
    val right: Map<String, HorizontalLink>,
    /** UP targets: overlapping tile above, or the nearest cell above when slots are focusable. */
    val up: Map<String, HorizontalLink> = emptyMap(),
    /** DOWN targets: nearest lower tile of the section, or the nearest cell below when slots are focusable. */
    val down: Map<String, HorizontalLink> = emptyMap(),
) {
    companion object {
        val Empty = HorizontalLinks(emptyMap(), emptyMap())
    }
}

/** Share of the score used by each field. Ints are small: columns and rows of one grid. */
private const val SCORE_COLUMN_BITS = 16
private const val SCORE_ROW_BITS = 6
private const val SCORE_GAP_BITS = 12

/**
 * Focus links of every cell, built once per layout. LEFT and RIGHT take the nearest tile over all sections, in global
 * columns. For RIGHT the candidates are the tiles whose first column is at or after the end of the tile, for LEFT the
 * mirror. Distance is the empty columns
 * between the two plus the rows between their row ranges (0 when the ranges overlap or touch), so the search grows
 * ring by ring. Among equally near candidates, in this order: rows overlapping, same first row, the one whose own
 * best opposite step is this tile (so the opposite key comes back, with no history), the one above before the one
 * below, fewer empty columns, then the topmost and leftmost. A neighbour right next to the tile in its own row
 * therefore always wins.
 *
 * Computed once per layout, as keys: a press only looks one up. It does not depend on what is composed. Cost is
 * quadratic in the number of tiles, which is a few hundred at most.
 *
 * Reachability: DOWN reaches every lower tile of the same section, not only one in the same columns
 * ([withFocusLinks]); UP keeps the older overlapping-column rule. A tile that is alone in its columns is reached by
 * LEFT or RIGHT only when it is the best candidate of some tile at its side, so it can be skipped when every such
 * tile has a nearer or better-tied candidate. This happens only with pinned tiles (flowed layouts leave no such tile),
 * and focus is never lost: the key then goes to the better candidate.
 *
 * The links are keys and group indices only. The grid scrolls an off-screen group into view before requesting focus,
 * so no target needs an attached [androidx.compose.ui.focus.FocusRequester] while this map is built.
 */
internal fun horizontalLinks(groups: List<SectionGroup>, withSlots: Boolean = false): HorizontalLinks {
    var count = 0
    for (sectionGroup in groups) {
        for (column in sectionGroup.group.columns) {
            count += column.tiles.size
            if (withSlots) count += Integer.bitCount(column.slotRows)
        }
    }
    if (count == 0) return HorizontalLinks.Empty
    val keys = arrayOfNulls<String>(count)
    val groupIndex = IntArray(count)
    val groupOfKey = HashMap<String, Int>(count)
    val upKeys = arrayOfNulls<String>(count)
    val downKeys = arrayOfNulls<String>(count)
    val colStart = IntArray(count)
    val colEnd = IntArray(count)
    val rowStart = IntArray(count)
    val rowEnd = IntArray(count)
    var index = 0
    groups.forEachIndexed { groupNumber, sectionGroup ->
        for (column in sectionGroup.group.columns) {
            for (tile in column.tiles) {
                keys[index] = tile.item.key
                groupIndex[index] = groupNumber
                groupOfKey[tile.item.key] = groupNumber
                upKeys[index] = tile.up
                downKeys[index] = tile.down
                colStart[index] = sectionGroup.columnOffset + tile.column
                colEnd[index] = colStart[index] + tile.span
                rowStart[index] = tile.row
                rowEnd[index] = tile.row + tile.rowSpan
                index++
            }
            if (!withSlots) continue
            val sectionColumn = sectionGroup.group.firstColumn + sectionGroup.group.columns.indexOf(column)
            for (row in 0 until column.cellRows) {
                if (column.slotRows and (1 shl row) == 0) continue
                keys[index] = slotKey(sectionGroup.sectionId, sectionColumn, row)
                groupIndex[index] = groupNumber
                colStart[index] = sectionGroup.columnOffset + sectionColumn
                colEnd[index] = colStart[index] + 1
                rowStart[index] = row
                rowEnd[index] = row + 1
                index++
            }
        }
    }

    /** Best candidate of tile [from] to its right (or left), or -1. [opposite] is the first pass of the other side. */
    fun best(from: Int, toRight: Boolean, opposite: IntArray?): Int {
        var bestIndex = -1
        var bestScore = Long.MAX_VALUE
        for (other in 0 until count) {
            val columnGap = if (toRight) colStart[other] - colEnd[from] else colStart[from] - colEnd[other]
            if (other == from || columnGap < 0) continue
            val overlaps = rowStart[other] < rowEnd[from] && rowStart[from] < rowEnd[other]
            val rowGap = if (overlaps) 0 else maxOf(rowStart[other] - rowEnd[from], rowStart[from] - rowEnd[other])
            val distance = columnGap + rowGap
            val sameRow = rowStart[other] == rowStart[from]
            val mutual = opposite != null && opposite[other] == from
            val above = rowStart[other] < rowStart[from]
            var score = distance.toLong()
            score = score * 2 + (if (overlaps) 0 else 1)
            score = score * 2 + (if (sameRow) 0 else 1)
            score = score * 2 + (if (mutual || opposite == null) 0 else 1)
            score = score * 2 + (if (above) 0 else 1)
            score = (score shl SCORE_GAP_BITS) + columnGap.coerceAtMost((1 shl SCORE_GAP_BITS) - 1)
            score = (score shl SCORE_ROW_BITS) + rowStart[other].coerceAtMost((1 shl SCORE_ROW_BITS) - 1)
            score = (score shl SCORE_COLUMN_BITS) + colStart[other].coerceAtMost((1 shl SCORE_COLUMN_BITS) - 1)
            if (score < bestScore) {
                bestScore = score
                bestIndex = other
            }
        }
        return bestIndex
    }

    val firstRight = IntArray(count) { best(it, toRight = true, opposite = null) }
    val firstLeft = IntArray(count) { best(it, toRight = false, opposite = null) }
    val left = HashMap<String, HorizontalLink>(count)
    val right = HashMap<String, HorizontalLink>(count)
    for (tile in 0 until count) {
        val key = keys[tile]!!
        val toRight = best(tile, toRight = true, opposite = firstLeft)
        if (toRight >= 0) right[key] = HorizontalLink(keys[toRight]!!, groupIndex[toRight])
        val toLeft = best(tile, toRight = false, opposite = firstRight)
        if (toLeft >= 0) left[key] = HorizontalLink(keys[toLeft]!!, groupIndex[toLeft])
    }
    // UP and DOWN of tiles: keys computed by the packer, resolved to the lazy group that holds the target.
    val up = HashMap<String, HorizontalLink>(count)
    val down = HashMap<String, HorizontalLink>(count)
    for (tile in 0 until count) {
        val key = keys[tile]!!
        upKeys[tile]?.let { target ->
            groupOfKey[target]?.let { group -> up[key] = HorizontalLink(target, group) }
        }
        downKeys[tile]?.let { target ->
            groupOfKey[target]?.let { group -> down[key] = HorizontalLink(target, group) }
        }
    }
    if (!withSlots) return HorizontalLinks(left, right, up, down)

    /** Nearest cell above (or below) [from] whose columns overlap: fewest rows between, then the one under the first column, then the leftmost. */
    fun vertical(from: Int, down: Boolean): Int {
        var bestIndex = -1
        var bestScore = Long.MAX_VALUE
        for (other in 0 until count) {
            if (other == from || colStart[other] >= colEnd[from] || colStart[from] >= colEnd[other]) continue
            val rowGap = if (down) rowStart[other] - rowEnd[from] else rowStart[from] - rowEnd[other]
            if (rowGap < 0) continue
            val covers = colStart[other] <= colStart[from] && colStart[from] < colEnd[other]
            var score = rowGap.toLong()
            score = score * 2 + (if (covers) 0 else 1)
            score = (score shl SCORE_COLUMN_BITS) + colStart[other].coerceAtMost((1 shl SCORE_COLUMN_BITS) - 1)
            score = (score shl SCORE_ROW_BITS) + rowStart[other].coerceAtMost((1 shl SCORE_ROW_BITS) - 1)
            if (score < bestScore) {
                bestScore = score
                bestIndex = other
            }
        }
        return bestIndex
    }
    // With focusable slots the cell walk replaces the tile-only links with links to the nearest tile or slot.
    up.clear()
    down.clear()
    for (cell in 0 until count) {
        val above = vertical(cell, down = false)
        if (above >= 0) up[keys[cell]!!] = HorizontalLink(keys[above]!!, groupIndex[above])
        val below = vertical(cell, down = true)
        if (below >= 0) down[keys[cell]!!] = HorizontalLink(keys[below]!!, groupIndex[below])
    }
    return HorizontalLinks(left, right, up, down)
}
