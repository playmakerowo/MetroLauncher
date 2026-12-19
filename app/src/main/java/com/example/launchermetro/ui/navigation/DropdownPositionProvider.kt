package com.example.launchermetro.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/**
 * Where a dropdown of [contentWidth] x [contentHeight] goes, in screen coordinates. The safe area is
 * [safeTop]..[safeBottom] vertically (below the status bar, above the navigation bar).
 *
 * Like a Windows context menu: below [anchor] if the whole content fits there; else above it if it
 * fits between the safe top and the anchor; else beside it, to the right, or to the left if there is
 * no room on the right. Beside, and in the fallback, it is shifted vertically to stay inside the safe
 * area. With no anchor it is centered in the safe area.
 */
internal fun dropdownPlacement(
    anchor: Rect?,
    screenWidth: Int,
    safeTop: Int,
    safeBottom: Int,
    contentWidth: Int,
    contentHeight: Int,
    gap: Int,
): IntOffset {
    val maxX = (screenWidth - contentWidth).coerceAtLeast(0)
    val maxY = (safeBottom - contentHeight).coerceAtLeast(safeTop)
    if (anchor == null) {
        val centeredY = safeTop + (safeBottom - safeTop - contentHeight) / 2
        return IntOffset(maxX / 2, centeredY.coerceIn(safeTop, maxY))
    }
    val x = anchor.left.roundToInt().coerceIn(0, maxX)
    val below = anchor.bottom.roundToInt()
    if (below + contentHeight <= safeBottom) return IntOffset(x, below)
    val above = anchor.top.roundToInt() - contentHeight
    if (above >= safeTop) return IntOffset(x, above)

    val top = anchor.top.roundToInt().coerceIn(safeTop, maxY)
    val right = anchor.right.roundToInt() + gap
    if (right + contentWidth <= screenWidth) return IntOffset(right, top)
    val left = anchor.left.roundToInt() - gap - contentWidth
    if (left >= 0) return IntOffset(left, top)
    return IntOffset(x, top)
}

/**
 * Dropdown drawn in the screen's own tree (not a Popup window, so BACK and D-pad stay with the
 * activity). The content is measured with the full safe area height, so it scrolls only when it is
 * taller than that. [anchor] is in the screen's coordinates (the caller converts window bounds).
 * [modifier] should fill the screen.
 */
@Composable
fun AnchoredDropdown(
    anchor: Rect?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.getTop(density)
    val navBottom = WindowInsets.navigationBars.getBottom(density)
    val gap = with(density) { DROPDOWN_GAP.roundToPx() }
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val screenWidth = constraints.maxWidth
        val screenHeight = constraints.maxHeight
        val safeTop = statusTop.coerceIn(0, screenHeight)
        val safeBottom = (screenHeight - navBottom).coerceIn(safeTop, screenHeight)
        val placeables = measurables.map {
            it.measure(Constraints(maxWidth = screenWidth, maxHeight = safeBottom - safeTop))
        }
        val width = placeables.maxOfOrNull { it.width } ?: 0
        val height = placeables.maxOfOrNull { it.height } ?: 0
        val offset = dropdownPlacement(anchor, screenWidth, safeTop, safeBottom, width, height, gap)
        layout(screenWidth, screenHeight) {
            placeables.forEach { it.place(offset.x, offset.y) }
        }
    }
}
