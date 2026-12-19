package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * What the new layout no longer draws while [motion] runs (see [LayoutPiece]): the removed tiles, which fade out in place,
 * and the tiles that end off screen, which slide out. Put it before the row, so it is drawn under it; the row covers it, so
 * it gets no touch, and it takes no focus. It is composed once per motion and leaves the composition when that ends.
 * [backgroundOf] is asked once per tile, when it is removed.
 */
@Composable
internal fun RemovedTiles(motion: TileMotion, scroller: GridScroller, grid: GridContent, backgroundOf: (key: String) -> Color) {
    if (!motion.showsPieces) return
    val inert = remember(grid) { grid.inert() }
    val density = LocalDensity.current
    val titleTop = with(density) { GRID_CONTENT_PADDING.calculateTopPadding().roundToPx() }
    val tilesTop = titleTop + with(density) { SECTION_TITLE_BAND.roundToPx() }
    // Not "visible": a widget that is leaving starts no timer and no collector.
    CompositionLocalProvider(LocalTileVisible provides false) {
        Box(Modifier.focusProperties { canFocus = false }.clearAndSetSemantics { }) {
            for (piece in motion.pieces) {
                key(piece.key) {
                    val tile = piece.tile
                    if (tile != null) {
                        GridTile(
                            item = tile.item,
                            span = tile.span,
                            rowSpan = tile.rowSpan,
                            moving = false,
                            background = remember { backgroundOf(piece.key) },
                            grid = inert,
                            pieceEffects = remember(motion, piece, scroller, tilesTop) { PieceEffects(motion, piece, scroller, tilesTop) },
                        )
                    } else {
                        val effects = remember(motion, piece, scroller, titleTop) { PieceEffects(motion, piece, scroller, titleTop) }
                        SectionTitle(
                            text = sectionTitleOf(piece.sectionId, piece.title.orEmpty()),
                            state = null,
                            entrance = null,
                            slide = effects::slide,
                            shown = effects::shownAmount,
                        )
                    }
                }
            }
        }
    }
}

/** Effects of a tile or title drawn by [RemovedTiles]: its place on screen and its fade, read in the layer block. */
private class PieceEffects(
    private val motion: TileMotion,
    private val piece: LayoutPiece,
    private val scroller: GridScroller,
    private val top: Int,
) : TileEffects(reveal = null, motions = null, key = piece.key) {
    override fun shownAmount(): Float = motion.amountOf(piece)

    override fun onFocusChanged(focused: Boolean) = Unit

    override fun slide(): Offset =
        Offset(scroller.screenX(piece.left), (top + piece.top).toFloat()) + if (piece.fades) Offset.Zero else motion.offsetOf(piece.key)
}
