package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import com.example.launchermetro.R
import com.example.launchermetro.data.MoreAppsEntry

/** Gap between the four squares of the glyph, as a fraction of the glyph edge. */
private const val MORE_APPS_GAP_FRACTION = 0.08f

/** Plus sign arm length and thickness in the fourth cell, as fractions of that cell. */
private const val MORE_APPS_PLUS_LENGTH_FRACTION = 0.7f
private const val MORE_APPS_PLUS_THICKNESS_FRACTION = 0.18f

/**
 * Short "Más apps" tile. Until the user moves it, it is the last tile. Long press and move mode work as for app tiles.
 * Translucent folder background with the slight [tileGradient], a flat white glyph
 * (three squares and a plus) at the normal icon size, and the label in the bottom-left corner. Focus
 * works as in [TileFrame]. Click calls [onClick], which opens the full app list.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun MoreAppsTile(
    width: Dp,
    height: Dp,
    colors: TileColors,
    onClick: () -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: (key: String) -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    val key = MoreAppsEntry.key
    val onFocus: () -> Unit = remember(key, onFocused) { { onFocused(key) } }
    val label = stringResource(R.string.more_apps)
    TileFrame(
        width = width,
        height = height,
        background = FOLDER_BACKGROUND,
        colors = colors,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
        backgroundBrush = remember { tileGradient(FOLDER_BACKGROUND) },
    ) {
        TileIconArea(height = height) { iconSize ->
            Canvas(modifier = Modifier.size(iconSize)) { drawMoreAppsGlyph() }
        }
        TileLabel(text = label, color = FOLDER_LABEL_COLOR)
    }
}

/**
 * Flat white glyph: three filled squares and a plus in the fourth cell. Geometry is in fractions of
 * the glyph edge, with no gradients.
 */
private fun DrawScope.drawMoreAppsGlyph() {
    val edge = size.minDimension
    val gap = edge * MORE_APPS_GAP_FRACTION
    val cell = (edge - gap) / 2f
    val ink = Color.White
    for (row in 0..1) {
        for (column in 0..1) {
            val left = column * (cell + gap)
            val top = row * (cell + gap)
            if (row == 1 && column == 1) {
                drawPlus(left, top, cell, ink)
            } else {
                drawRect(ink, topLeft = Offset(left, top), size = Size(cell, cell))
            }
        }
    }
}

/** Plus sign centered in the cell at ([left], [top]) of edge [cell]. */
private fun DrawScope.drawPlus(left: Float, top: Float, cell: Float, color: Color) {
    val arm = cell * MORE_APPS_PLUS_LENGTH_FRACTION
    val thickness = cell * MORE_APPS_PLUS_THICKNESS_FRACTION
    val armLeft = left + (cell - arm) / 2f
    val armTop = top + (cell - arm) / 2f
    val centerX = left + cell / 2f - thickness / 2f
    val centerY = top + cell / 2f - thickness / 2f
    drawRect(color, topLeft = Offset(armLeft, centerY), size = Size(arm, thickness))
    drawRect(color, topLeft = Offset(centerX, armTop), size = Size(thickness, arm))
}
