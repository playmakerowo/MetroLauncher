package com.example.launchermetro.ui.tiles

/**
 * The [tiles] of one section with their UP and DOWN targets filled in, as item keys. Computed once per layout of the
 * section. UP keeps the old rule: the nearest tile above whose columns overlap this tile's, with the default search
 * left alone when there is none, so the top bar stays reachable.
 *
 * DOWN first tries the nearest tile below whose columns overlap this tile's. When there is no such tile, it takes the
 * nearest lower tile of the same section that starts below this tile's last row: fewest rows, then fewest columns
 * between the two rectangles, then leftmost. When no lower tile exists, there is no target: the grid consumes the key
 * and focus stays here, so DOWN never leaves the section.
 *
 * Only keys are stored. The grid owns the key press and scrolls an off-screen target into view before asking it for
 * focus, so no unattached [androidx.compose.ui.focus.FocusRequester] is ever put in focus properties.
 */
internal fun withFocusLinks(tiles: List<PlacedTile>): List<PlacedTile> = tiles.map { tile ->
    tile.copy(
        up = nearestAbove(tile, tiles)?.item?.key,
        down = nearestBelow(tile, tiles)?.item?.key,
    )
}

private fun nearestBelow(tile: PlacedTile, tiles: List<PlacedTile>): PlacedTile? {
    var best: PlacedTile? = null
    for (other in tiles) {
        if (other.row < tile.row + tile.rowSpan || !overlaps(tile, other)) continue
        if (isCloser(other, best, tile) { it.row }) best = other
    }
    if (best != null) return best
    // No tile below in the same columns: any lower tile of the section wins, nearest by rows first.
    for (other in tiles) {
        if (other.row < tile.row + tile.rowSpan) continue
        if (isCloserFallback(other, best, tile)) best = other
    }
    return best
}

private fun nearestAbove(tile: PlacedTile, tiles: List<PlacedTile>): PlacedTile? {
    var best: PlacedTile? = null
    for (other in tiles) {
        if (other.row + other.rowSpan > tile.row || !overlaps(tile, other)) continue
        if (isCloser(other, best, tile) { -(it.row + it.rowSpan) }) best = other
    }
    return best
}

/**
 * True when [candidate] is a better target than [current]: smaller [distance], then covering the tile's first
 * column, then the leftmost column. [distance] orders candidates in the search direction (smaller is nearer).
 */
private inline fun isCloser(
    candidate: PlacedTile,
    current: PlacedTile?,
    tile: PlacedTile,
    distance: (PlacedTile) -> Int,
): Boolean {
    if (current == null) return true
    val byDistance = distance(candidate) - distance(current)
    if (byDistance != 0) return byDistance < 0
    val candidateCovers = covers(candidate, tile.column)
    if (candidateCovers != covers(current, tile.column)) return candidateCovers
    return candidate.column < current.column
}

/** Fallback DOWN order: fewest rows, then fewest empty columns, then leftmost. */
private fun isCloserFallback(candidate: PlacedTile, current: PlacedTile?, tile: PlacedTile): Boolean {
    if (current == null) return true
    val byRows = candidate.row - current.row
    if (byRows != 0) return byRows < 0
    val byColumns = columnGap(candidate, tile) - columnGap(current, tile)
    if (byColumns != 0) return byColumns < 0
    return candidate.column < current.column
}

private fun columnGap(a: PlacedTile, b: PlacedTile): Int =
    maxOf(0, a.column - (b.column + b.span), b.column - (a.column + a.span))

private fun covers(tile: PlacedTile, column: Int): Boolean =
    tile.column <= column && column < tile.column + tile.span

private fun overlaps(a: PlacedTile, b: PlacedTile): Boolean =
    b.column < a.column + a.span && a.column < b.column + b.span
