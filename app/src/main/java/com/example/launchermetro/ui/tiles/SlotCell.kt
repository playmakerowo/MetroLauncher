package com.example.launchermetro.ui.tiles

import com.example.launchermetro.ui.navigation.navSoundOnFocus
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.ceil

/**
 * An empty cell of a section, in section columns and rows: the same coordinates as a move step. Slots exist only in
 * edit mode (see [MetroTileGrid]).
 */
@Immutable
data class SlotTarget(val sectionId: String, val column: Int, val row: Int)

/** Prefix of the focus key of a slot, so it never clashes with an item key. */
internal const val SLOT_KEY_PREFIX = "slot:"

/** Focus key of a slot: the one its requester and the focus report use. */
internal fun slotKey(sectionId: String, column: Int, row: Int): String = "$SLOT_KEY_PREFIX$sectionId:$column:$row"

internal fun SlotTarget.key(): String = slotKey(sectionId, column, row)

/** A slot of one group: [column] is the index inside the group, [target] its place in the section. */
internal class SlotCell(val column: Int, val row: Int, val target: SlotTarget) {
    val key: String = target.key()
}

/** The slots of [group], in cell order. Empty unless the grid shows focusable slots. */
internal fun slotsOf(group: ColumnGroup, sectionId: String): List<SlotCell> {
    val slots = ArrayList<SlotCell>()
    group.columns.forEachIndexed { index, column ->
        for (row in 0 until column.cellRows) {
            if (column.slotRows and (1 shl row) == 0) continue
            slots += SlotCell(index, row, SlotTarget(sectionId, group.firstColumn + index, row))
        }
    }
    return slots
}

/** Plain holder for the last placed coordinates of a slot: read only on a click. */
private class SlotBounds {
    var coordinates: LayoutCoordinates? = null
}

/**
 * One focusable empty cell. A click (OK on release, or a tap) selects it once. Focus draws the same two-line selection
 * as tiles and a flat "+" in the middle; the state is read in the draw phase only. The background of the free cell is
 * drawn by the group, not here. [slide] is how far the section is drawn from its place (see [TileMotion]).
 */
@Composable
internal fun SlotNode(slot: SlotCell, description: String, grid: GridContent, slide: (() -> Offset)?) {
    val key = slot.key
    val requester = grid.requesters.getOrPut(key) { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val bounds = remember { SlotBounds() }
    val interactionSource = remember { MutableInteractionSource() }
    DisposableEffect(key, grid.focusReport) {
        onDispose { grid.focusReport.onTileGone(key) }
    }
    val borderColor = grid.colors.focusBorder
    val corner = LocalTileCorner.current
    Box(
        modifier = Modifier
        .size(grid.cell)
        .focusRequester(requester)
        .onFocusChanged {
            focused = it.isFocused
            if (it.isFocused) {
                grid.focusReport.noteFocus(key)
                grid.focusReport.packageName = key
                grid.focusReport.focusedKey = key
                grid.onSlotFocused(slot.target)
            }
        }
        .navSoundOnFocus()
        .onPlaced { bounds.coordinates = it }
        .semantics { contentDescription = description }
        .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) {
            bounds.coordinates?.takeIf { it.isAttached }?.let { grid.onSlotSelect(slot.target, it.boundsInWindow()) }
        }
        .drawBehind {
            if (!focused) return@drawBehind
            translate(left = slide?.invoke()?.x ?: 0f) {
                drawSelection(
                    area = size,
                    outerWidth = ceil(TILE_FOCUS_BORDER_WIDTH.toPx()),
                    outer = borderColor,
                    innerWidth = ceil(TILE_FOCUS_INNER_WIDTH.toPx()),
                    inner = TILE_FOCUS_INNER_COLOR,
                    radius = corner.toPx(),
                )
                val arm = size.minDimension * SLOT_PLUS_FRACTION
                val thickness = SLOT_PLUS_WIDTH.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                drawRect(borderColor, Offset(center.x - arm / 2f, center.y - thickness / 2f), Size(arm, thickness))
                drawRect(borderColor, Offset(center.x - thickness / 2f, center.y - arm / 2f), Size(thickness, arm))
            }
        }
    )
}
