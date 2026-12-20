package com.example.launchermetro.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Thin lines between menu rows. They are drawn in the gap the panel already leaves between rows
 * ([OVERLAY_PANEL_SPACING]), inset by the row text padding, so no row, panel or scroll size changes and a focused row's
 * outline (inside its own bounds) is never touched.
 */
private fun DrawScope.drawSeparator(centerY: Float, width: Float) {
    val thickness = max(OVERLAY_SEPARATOR_WIDTH.toPx(), 1f)
    val inset = OVERLAY_ROW_PADDING.toPx()
    if (width <= inset * 2) return
    drawRect(
        color = OVERLAY_SEPARATOR_COLOR,
        topLeft = Offset(inset, (centerY - thickness / 2).roundToInt().toFloat()),
        size = Size(width - inset * 2, thickness),
    )
}

/** Line in the gap above this row, for rows of a lazy list (the first row of the list does not use it). */
internal fun Modifier.separatorAbove(): Modifier = drawBehind {
    drawSeparator(-OVERLAY_PANEL_SPACING.toPx() / 2, size.width)
}

/** Where a panel's children sit, recorded by [TrackingArrangement] and read only while drawing. */
internal class SeparatorTracker {
    /** Vertical centers of the gaps between consecutive children, in the column's own coordinates. */
    var gaps: List<Int> by mutableStateOf(emptyList())
}

/** [OVERLAY_PANEL_SPACING] spacing like before; it only notes where each gap is. */
internal class TrackingArrangement(
    private val tracker: SeparatorTracker,
    private val base: Arrangement.Vertical = Arrangement.spacedBy(OVERLAY_PANEL_SPACING),
) : Arrangement.Vertical by base {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        with(base) { arrange(totalSize, sizes, outPositions) }
        val found = ArrayList<Int>(sizes.size)
        for (i in 0 until sizes.size - 1) {
            if (sizes[i] > 0 && sizes[i + 1] > 0) {
                val end = outPositions[i] + sizes[i]
                found.add(end + (outPositions[i + 1] - end) / 2)
            }
        }
        if (found != tracker.gaps) tracker.gaps = found
    }
}

/** Draws the recorded lines. Goes after the scroll in the modifier chain, so it moves with the rows. */
internal fun Modifier.panelSeparators(tracker: SeparatorTracker): Modifier = drawBehind {
    for (y in tracker.gaps) drawSeparator(y.toFloat(), size.width)
}
