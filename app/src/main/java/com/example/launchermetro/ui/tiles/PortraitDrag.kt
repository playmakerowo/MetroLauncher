package com.example.launchermetro.ui.tiles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.example.launchermetro.data.LauncherSection
import com.example.launchermetro.data.MoreAppsEntry
import com.example.launchermetro.data.PortraitLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.withFrameNanos
import kotlin.math.floor

/**
 * Slides of the tiles to their new places while a tile is dragged in portrait. Places are the ones of the whole list (see
 * [portraitPositions]), so scrolling does not move them. One progress value is shared by all tiles; it is read only in the
 * layer block of each tile, so a slide does not recompose anything.
 */
internal class PortraitSlides {
    private val progress = mutableFloatStateOf(1f)
    private var deltas: Map<String, Offset> = emptyMap()
    private var previous: Map<String, Offset> = emptyMap()
    private var metrics: PortraitMetrics? = null

    fun offsetOf(key: String): Offset {
        val delta = deltas[key] ?: return Offset.Zero
        return delta * (1f - progress.floatValue)
    }

    /** Records the new places. Returns a token when some tile has to slide to its new place, else null. */
    fun update(places: Map<String, Offset>, m: PortraitMetrics): Any? {
        val old = previous
        val sameSize = metrics == m
        previous = places
        metrics = m
        if (!sameSize || old.isEmpty()) {
            deltas = emptyMap()
            return null
        }
        val next = HashMap<String, Offset>()
        for ((key, place) in places) {
            val before = old[key] ?: continue
            // What is still on its way continues from where it is drawn now.
            val start = before - place + offsetOf(key)
            if (start != Offset.Zero) next[key] = start
        }
        deltas = next
        if (next.isEmpty()) return null
        progress.floatValue = 0f
        return Any()
    }

    suspend fun run() {
        animate(0f, 1f, animationSpec = tween(TILE_MOVE_DURATION_MS, easing = TILE_MOVE_EASING)) { value, _ ->
            progress.floatValue = value
        }
        deltas = emptyMap()
    }
}

/** What the grid gives to [PortraitDrag] after each composition. [sections] are the stored ones, without the preview. */
internal class PortraitDragInput(
    val sections: List<LauncherSection>,
    val groups: List<PortraitGroup>,
    val rows: Int,
    val columns: Int,
    val clockCells: Int,
    val weekCells: Int,
    val enabled: Boolean,
    val animated: Boolean,
    val onStart: (key: String) -> Unit,
    val onDrop: (key: String, sectionId: String, layouts: Map<String, PortraitLayout>) -> Unit,
    val onHold: (key: String, bounds: Rect) -> Unit,
)

/** The tile under the finger: where it began, where the finger took it, and the finger's place then. */
internal class DraggedPortraitTile(
    val tile: PortraitTile,
    val originSection: String,
    /** Every section's tiles at pick-up: each move is computed from these, so tiles passed over return. */
    val start: Map<String, List<PortraitTile>>,
    val grab: Offset,
    val liftedAt: Offset,
) {
    val key: String get() = tile.item.key
}

/** The tile under a point of the list, and its group. */
private class PortraitHit(val group: PortraitGroup, val tile: PortraitTile?)

/** A cell of a section where the dragged tile's top-left corner goes. */
private data class PortraitCellTarget(val sectionId: String, val column: Int, val row: Int)

/**
 * Reorder by touch in portrait, in edit mode. A finger that stays still on a tile lifts it (like [TileDrag]): from then on
 * it is drawn once, above the list (see [PortraitDraggedLayer]), and follows the finger in its layer block. Its tile in the
 * list keeps its place but is not drawn.
 *
 * Nothing is saved during the drag. [preview] is the layout with the tile on the cell nearest to its own corner; the grid packs
 * the sections with it, so what is seen is what the drop saves. It changes only when the tile has moved
 * [DRAG_KEEP_FRACTION] of a cell since the last change, so tiles of one, two or three cells do not make it flicker. After a
 * drop it stays until the stored sections have it, or [DRAG_PUBLISH_TIMEOUT_MS] pass, so no frame goes back to the old layout.
 *
 * The dragged tile is kept in this class, not in the list, so it is not lost when its lazy item leaves composition while the
 * list scrolls by itself near the top or bottom edge.
 */
internal class PortraitDrag(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val memory: PortraitMemory,
) {
    /** The tile drawn above the list, from pick-up until it is back in its place. */
    var tile: DraggedPortraitTile? by mutableStateOf(null)
        private set

    /** Key of the tile while the finger has it. */
    var heldKey: String? by mutableStateOf(null)
        private set

    var preview: PortraitPreview? by mutableStateOf(null)
        private set

    /** The finger that lifted a tile is still down, also after a cancel: its long press is not a click of the tile. */
    var ownsTouch = false
        private set

    var box: LayoutCoordinates? = null
    var metrics: PortraitMetrics? = null
    private var input: PortraitDragInput? = null

    private var slop = 0f
    private var edgeZone = 0f
    private var scrollSpeed = 0f

    private val x = mutableFloatStateOf(0f)
    private val y = mutableFloatStateOf(0f)

    /** 0 while the finger has the tile, then up to 1 when it is in its place. */
    private val settled = mutableFloatStateOf(0f)
    private var moved = false

    /** Pixels the list has scrolled by itself since the pick-up, so the finger is followed in list space. */
    private var scrolled = 0f
    private var anchor: Offset? = null

    /** The cell the tile is shown on now; the one it was picked up from at first. */
    private var current: PortraitCellTarget? = null
    private var leftEdges = false
    private var direction = 0
    private var scrollJob: Job? = null
    private var pending = false
    private var publishJob: Job? = null

    /** After each composition of the grid: ends a drag that can no longer go on, and a preview that has been saved. */
    fun update(next: PortraitDragInput) {
        input = next
        val key = heldKey
        val shown = preview
        if (key != null) {
            if (!next.enabled || next.sections.none { section -> section.items.any { it.key == key } }) cancel()
        } else if (shown != null && pending && next.has(shown)) {
            forget()
        }
    }

    private fun forget() {
        publishJob?.cancel()
        pending = false
        preview = null
    }

    /** True when the stored sections already have the layout that [shown] stands for. */
    private fun PortraitDragInput.has(shown: PortraitPreview): Boolean {
        val target = sections.firstOrNull { it.id == shown.sectionId } ?: return true
        return target.portraitLayout == shown.layouts[shown.sectionId]
    }

    // --- Where things are, from the list's layout and the packed groups ---

    private fun hitTest(at: Offset): PortraitHit? {
        val m = metrics ?: return null
        val now = input ?: return null
        val groups = now.groups
        val info = listState.layoutInfo
        for (item in info.visibleItemsInfo) {
            val group = groups.getOrNull(item.index) ?: continue
            val top = (item.offset - info.viewportStartOffset).toFloat()
            if (at.y < top || at.y >= top + item.size) continue
            val band = if (group.title != null) m.band else 0f
            val column = floor((at.x - m.side) / m.pitch).toInt().coerceIn(0, now.columns - 1)
            val row = group.firstRow + floor((at.y - top - band) / m.pitch).toInt().coerceAtLeast(0)
            val hit = group.tiles.firstOrNull {
                column in it.column until it.column + it.span && row in it.row until it.row + it.rowSpan
            }
            return PortraitHit(group, hit)
        }
        return null
    }

    /** The tile's place in the box (the list's), or null when its lazy item is not on screen. */
    private fun rectOf(key: String): Rect? {
        val m = metrics ?: return null
        val groups = input?.groups ?: return null
        val index = groups.indexOfFirst { group -> group.tiles.any { it.item.key == key } }
        if (index < 0) return null
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
        val group = groups[index]
        val placed = group.tiles.first { it.item.key == key }
        val band = if (group.title != null) m.band else 0f
        val left = m.side + placed.column * m.pitch
        val top = (item.offset - info.viewportStartOffset) + band + (placed.row - group.firstRow) * m.pitch
        return Rect(left, top, left + placed.span * m.pitch - m.gutter, top + placed.rowSpan * m.pitch - m.gutter)
    }

    // --- Pick-up, move, drop ---

    private fun lift(at: Offset): Boolean {
        val now = input?.takeIf { it.enabled } ?: return false
        if (tile != null || preview != null) return false
        val hit = hitTest(at) ?: return false
        val placed = hit.tile ?: return false
        val rect = rectOf(placed.item.key) ?: return false
        moved = false
        leftEdges = false
        scrolled = 0f
        anchor = null
        settled.floatValue = 0f
        val start = now.groups.groupBy { it.sectionId }.mapValues { (_, groups) -> groups.flatMap { it.tiles } }
        tile = DraggedPortraitTile(placed, hit.group.sectionId, start, grab = at - rect.topLeft, liftedAt = at)
        current = PortraitCellTarget(hit.group.sectionId, placed.column, placed.row)
        x.floatValue = rect.left
        y.floatValue = rect.top
        heldKey = placed.item.key
        ownsTouch = true
        now.onStart(placed.item.key)
        return true
    }

    private fun moveTo(at: Offset) {
        val dragged = tile ?: return
        x.floatValue = at.x - dragged.grab.x
        y.floatValue = at.y - dragged.grab.y
        if (!moved && (at - dragged.liftedAt).getDistance() <= slop) return
        moved = true
        retarget()
        steer(at, dragged.liftedAt)
    }

    /**
     * Finds the cell nearest to the dragged tile's own top-left corner (not the finger), so a large tile lands exactly where
     * it is seen. When it is another cell, shows the layout with the tile there. Only the tiles it overlaps move.
     */
    private fun retarget() {
        val dragged = tile ?: return
        val m = metrics ?: return
        if (heldKey == null) return
        val corner = Offset(x.floatValue, y.floatValue)
        val content = Offset(corner.x, corner.y + scrolled)
        val last = anchor
        if (last != null && (content - last).getDistance() < m.cell * DRAG_KEEP_FRACTION) return
        val target = cellAt(corner, dragged) ?: return
        // "More apps" stays in its own section.
        if (dragged.tile.item is MoreAppsEntry && target.sectionId != dragged.originSection) return
        if (target == current) return
        current = target
        anchor = content
        val origin = PortraitCellTarget(dragged.originSection, dragged.tile.column, dragged.tile.row)
        preview = if (target == origin) null else buildPreview(dragged, target)
    }

    /**
     * The cell for the tile whose top-left corner is at [corner]: in the section of the list item nearest to it, clamped to the
     * width, and no lower than the first empty row of that section.
     */
    private fun cellAt(corner: Offset, dragged: DraggedPortraitTile): PortraitCellTarget? {
        val m = metrics ?: return null
        val now = input ?: return null
        val info = listState.layoutInfo
        var best: PortraitGroup? = null
        var bestTop = 0f
        var bestDistance = Float.MAX_VALUE
        for (item in info.visibleItemsInfo) {
            val group = now.groups.getOrNull(item.index) ?: continue
            val top = (item.offset - info.viewportStartOffset).toFloat()
            val distance = maxOf(top - corner.y, corner.y - (top + item.size), 0f)
            if (distance < bestDistance) {
                bestDistance = distance
                best = group
                bestTop = top
            }
        }
        val group = best ?: return null
        val band = if (group.title != null) m.band else 0f
        val column = Math.round((corner.x - m.side) / m.pitch).coerceIn(0, now.columns - dragged.tile.span)
        val others = dragged.start[group.sectionId].orEmpty().filter { it.item.key != dragged.key }
        val lastRow = others.maxOfOrNull { it.row + it.rowSpan } ?: 0
        val row = (group.firstRow + Math.round((corner.y - bestTop - band) / m.pitch)).coerceIn(0, lastRow)
        return PortraitCellTarget(group.sectionId, column, row)
    }

    /** The layouts with the tile on [target] and the tiles it overlaps moved, computed from the layout at pick-up. */
    private fun buildPreview(dragged: DraggedPortraitTile, target: PortraitCellTarget): PortraitPreview {
        val columns = input?.columns ?: return PortraitPreview(dragged.tile.item, target.sectionId, emptyMap())
        val others = dragged.start[target.sectionId].orEmpty().filter { it.item.key != dragged.key }
        val placed = dragged.tile.copy(row = target.row, column = target.column)
        val layouts = HashMap<String, PortraitLayout>()
        layouts[target.sectionId] = portraitLayoutOf(placePortraitTile(others, placed, columns), columns)
        // The section it leaves keeps its places, with a hole where the tile was.
        if (target.sectionId != dragged.originSection) {
            layouts[dragged.originSection] =
                portraitLayoutOf(dragged.start[dragged.originSection].orEmpty().filter { it.item.key != dragged.key }, columns)
        }
        return PortraitPreview(dragged.tile.item, target.sectionId, layouts)
    }

    /** Scrolls while the finger is near the top or the bottom edge. A tile picked up there only scrolls once it moves that way. */
    private fun steer(at: Offset, from: Offset) {
        // The bottom edge is the one of R88: the top of the navigation bar, read now so a changed inset is followed.
        val edge = listState.layoutInfo.viewportSize.height - memory.bottomInset
        val top = at.y < edgeZone
        val bottom = at.y > edge - edgeZone
        if (!top && !bottom) leftEdges = true
        val next = when {
            top && (leftEdges || at.y < from.y - slop) -> -1
            bottom && (leftEdges || at.y > from.y + slop) -> 1
            else -> 0
        }
        scrollBy(next)
    }

    private fun scrollBy(next: Int) {
        if (next == direction) return
        direction = next
        scrollJob?.cancel()
        if (next == 0) return
        scrollJob = scope.launch {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val seconds = minOf((now - last) / NANOS_PER_SECOND, DRAG_SCROLL_MAX_FRAME_SECONDS)
                last = now
                scrolled += listState.dispatchRawDelta(next * scrollSpeed * seconds)
                retarget()
            }
        }
    }

    /** The finger is up. Not moved: the tile's menu. On another place: one save. On its own place: nothing. */
    private fun release() {
        val dragged = tile ?: return
        val now = input ?: return
        val drop = preview
        end()
        if (!moved) {
            forget()
            now.onHold(dragged.key, boundsOf(dragged.key))
        } else if (drop == null) {
            forget()
        } else {
            pending = true
            publishJob?.cancel()
            publishJob = scope.launch {
                delay(DRAG_PUBLISH_TIMEOUT_MS)
                forget()
            }
            now.onDrop(dragged.key, drop.sectionId, drop.layouts)
        }
    }

    /** The tile goes back to where it was picked up, and nothing is saved. */
    fun cancel() {
        if (heldKey == null) return
        end()
        forget()
    }

    private fun end() {
        heldKey = null
        scrollBy(0)
        scope.launch {
            if (input?.animated == true) {
                animate(0f, 1f, animationSpec = tween(TILE_MOVE_DURATION_MS, easing = TILE_MOVE_EASING)) { value, _ ->
                    settled.floatValue = value
                }
            }
            tile = null
        }
    }

    /** Where the dragged tile is drawn in the box. Read it in a layer block. */
    fun corner(key: String): Offset {
        val finger = Offset(x.floatValue, y.floatValue)
        val share = settled.floatValue
        if (share == 0f) return finger
        val home = rectOf(key)?.topLeft ?: return finger
        return finger + (home - finger) * share
    }

    /** Window bounds of a tile at rest, as a long press on it reports them. */
    private fun boundsOf(key: String): Rect {
        val rect = rectOf(key) ?: return Rect.Zero
        val area = box?.takeIf { it.isAttached } ?: return Rect.Zero
        val corner = rect.topLeft + area.positionInWindow()
        return Rect(corner, Size(rect.width, rect.height)).intersect(area.boundsInWindow())
    }

    /**
     * Before the tiles and the list see each event, and without taking any until a tile is lifted: until then a tap, a
     * swipe or a fling are theirs. After that it takes them all, so there is no click, no long press and no scroll by the
     * finger.
     */
    suspend fun detect(scope: PointerInputScope) = with(scope) {
        slop = viewConfiguration.touchSlop
        edgeZone = DRAG_EDGE_ZONE.toPx()
        scrollSpeed = DRAG_SCROLL_SPEED.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var last = down.position
            val ended = withTimeoutOrNull(DRAG_HOLD_MS) {
                var over = false
                while (!over) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    last = change?.position ?: last
                    over = change == null || !change.pressed || event.changes.size > 1 || (last - down.position).getDistance() > slop
                }
                true
            }
            if (ended != null || !lift(last)) return@awaitEachGesture
            try {
                var event: PointerEvent
                do {
                    event = awaitPointerEvent(PointerEventPass.Initial)
                    if (heldKey != null) {
                        val change = event.changes.firstOrNull { it.id == down.id }
                        // A gesture that the system cancels ends with a consumed "up".
                        if (change == null || change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) {
                            cancel()
                        } else {
                            moveTo(change.position)
                            if (!change.pressed) release()
                        }
                    }
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            } finally {
                // Also when the detector goes away, with the edit mode.
                cancel()
                ownsTouch = false
            }
        }
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000f
    }
}

/** The touch side of [PortraitDrag], for the box that holds the list and the dragged tile. Only in edit mode. */
internal fun Modifier.portraitDrag(drag: PortraitDrag): Modifier =
    onPlaced { drag.box = it }.pointerInput(drag) { drag.detect(this) }

/** Draws the dragged tile above the list, with the look of a held tile. Composed once per drag. It takes no focus. */
@Composable
internal fun PortraitDraggedLayer(drag: PortraitDrag, grid: GridContent, backgroundOf: (key: String) -> Color) {
    val dragged = drag.tile ?: return
    val inert = remember(grid) { grid.inert() }
    // Not "visible": the copy of a widget starts no timer and no collector.
    CompositionLocalProvider(LocalTileVisible provides false) {
        Box(Modifier.focusProperties { canFocus = false }.clearAndSetSemantics { }) {
            key(dragged) {
                // At rest in the first frame, so it grows as a held tile does.
                var lifted by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { lifted = true }
                GridTile(
                    item = dragged.tile.item,
                    span = dragged.tile.span,
                    rowSpan = dragged.tile.rowSpan,
                    moving = lifted && drag.heldKey != null,
                    background = backgroundOf(dragged.key),
                    grid = inert,
                    pieceEffects = remember { PortraitDraggedEffects(drag, dragged.key) },
                )
            }
        }
    }
}

/** The dragged tile above the list: always shown, at the finger. */
private class PortraitDraggedEffects(private val drag: PortraitDrag, private val key: String) :
    TileEffects(reveal = null, motions = null, key = key) {
    override fun shownAmount(): Float = 1f

    override fun onFocusChanged(focused: Boolean) = Unit

    override fun slide(): Offset = drag.corner(key)
}
