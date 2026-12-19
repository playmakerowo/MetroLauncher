package com.example.launchermetro.ui.tiles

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
import com.example.launchermetro.data.TilePin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** What the grid gives to [TileDrag] after each composition. [sections] are the stored ones, without the preview. */
internal class DragInput(
    val sections: List<LauncherSection>,
    val groups: List<SectionGroup>,
    val cells: Int,
    val clockCells: Int,
    val weekCells: Int,
    val enabled: Boolean,
    val animated: Boolean,
    val onStart: (key: String) -> Unit,
    val onDrop: (key: String, pins: Map<String, Map<String, TilePin>>) -> Unit,
    val onHold: (key: String, bounds: Rect) -> Unit,
)

/** The tile under the finger: its cell at pick-up, where the finger took it, and the finger's place then. */
internal class DraggedTile(val tile: PlacedTile, val start: SlotTarget, val grab: Offset, val liftedAt: Offset) {
    val key: String get() = tile.item.key
}

/**
 * Reorder by touch in move mode. A finger that stays still on a tile lifts it: from then on it is drawn once, above the row
 * (see [DraggedTileLayer]), and follows the finger in its layer block. Its tile in the row is there but not drawn.
 *
 * Nothing is saved during the drag. [pins] is the layout with the tile on the cell under it, by the rule of the D-pad
 * moves (see [moveTo]); the grid draws its sections with them, so what is seen is what the drop saves. They are computed
 * again only when that cell changes. To cancel is to forget them. After a drop they stay until the stored sections have
 * them, so no frame goes back to the old layout.
 *
 * [tile], [heldKey] and [pins] are state read in composition; they change on pick-up, per cell and at the end. The finger's
 * place is read only in the layer phase.
 */
internal class TileDrag(
    private val listState: LazyListState,
    private val scroller: GridScroller,
    private val scope: CoroutineScope,
) {
    /** The tile drawn above the row, from pick-up until it is back in its place. */
    var tile: DraggedTile? by mutableStateOf(null)
        private set

    /** Key of the tile while the finger has it. */
    var heldKey: String? by mutableStateOf(null)
        private set

    var pins: Map<String, Map<String, TilePin>>? by mutableStateOf(null)
        private set

    /**
     * The last dragged tile, while the finger decides what is on screen: the grid does not scroll to the tile in use. The
     * first focus after the drag ends it.
     */
    var viewKey: String? = null
        private set

    /** The finger that lifted a tile is still down, also after a cancel: its long press is not a click of the tile. */
    var ownsTouch = false
        private set

    var input: DragInput? = null
        private set
    var edge: TileEdge? = null
    var box: LayoutCoordinates? = null

    // In pixels, set when the gesture detector starts.
    private var slop = 0f
    private var edgeZone = 0f
    private var scrollSpeed = 0f
    private var tilesTop = 0f

    private val x = mutableFloatStateOf(0f)
    private val y = mutableFloatStateOf(0f)

    /** 0 while the finger has the tile, then up to 1 when it is in its place. */
    private val settled = mutableFloatStateOf(0f)
    private var moved = false

    /** The finger has been away from both edges, so being near one is on purpose. */
    private var leftEdges = false
    private var target: SlotTarget? = null
    private var asked: SlotTarget? = null
    private var step: MoveStep? = null
    private var start: MoveStart? = null
    private var startSections: List<LauncherSection>? = null
    private var publishJob: Job? = null

    /** After each composition of the grid: ends a drag that can no longer go on, and a preview that has been saved. */
    fun update(next: DragInput) {
        input = next
        val key = heldKey
        val saved = pins
        if (key != null) {
            if (!next.enabled || next.sections.none { section -> section.items.any { it.key == key } }) cancel()
        } else if (saved != null && next.sections.have(saved)) {
            forgetPins()
        }
    }

    /** Focus is in use again: see [viewKey]. */
    fun releaseView() {
        if (heldKey == null) viewKey = null
    }

    private fun forgetPins() {
        publishJob?.cancel()
        pins = null
    }

    /** Picks up the tile under [at], a place in the grid's box. False when there is none, or the last one is not settled. */
    private fun lift(at: Offset): Boolean {
        val now = input?.takeIf { it.enabled } ?: return false
        val layout = scroller.geometry ?: return false
        if (tile != null || pins != null) return false
        val key = layout.tileAt(scroller.contentX(at.x).roundToInt(), (at.y - tilesTop).roundToInt()) ?: return false
        // Cut by the right edge, so it is not seen.
        if (edge?.revealOf(key)?.shown == false) return false
        val place = layout.place(key) ?: return false
        val (_, placed) = findTile(now.groups, key) ?: return false
        scroller.hold()
        val cell = SlotTarget(place.sectionId, placed.column, placed.row)
        target = cell
        asked = cell
        step = null
        start = null
        moved = false
        leftEdges = false
        settled.floatValue = 0f
        val corner = Offset(scroller.screenX(place.left), tilesTop + place.top)
        tile = DraggedTile(placed, cell, grab = at - corner, liftedAt = at)
        x.floatValue = corner.x
        y.floatValue = corner.y
        viewKey = key
        heldKey = key
        ownsTouch = true
        now.onStart(key)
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

    /** Finds the cell under the tile, from its place on screen and the scroll position. Cheap while it is the same one. */
    private fun retarget() {
        val dragged = tile ?: return
        val current = target ?: return
        val now = input ?: return
        val layout = scroller.geometry ?: return
        if (heldKey == null) return
        val cell = layout.cellAt(
            span = dragged.tile.span,
            rowSpan = dragged.tile.rowSpan,
            left = scroller.contentX(x.floatValue).roundToInt(),
            top = (y.floatValue - tilesTop).roundToInt(),
            current = current,
        )
        if (cell == null || cell == current || cell == asked) return
        asked = cell
        val next = moveTo(
            sections = now.sections,
            key = dragged.key,
            sectionId = cell.sectionId,
            column = cell.column,
            row = cell.row,
            cellsPerColumn = now.cells,
            clockCells = now.clockCells,
            weekCells = now.weekCells,
            // Nothing is saved meanwhile, so it only changes when something else does (an app was installed).
            start = start.takeIf { startSections === now.sections },
        ) ?: return
        start = next.start
        startSections = now.sections
        val placed = SlotTarget(next.sectionId, next.column, next.row)
        if (placed == current) return
        target = placed
        step = next
        pins = if (placed == dragged.start) null else next.pins
    }

    /** Scrolls while the finger is near an edge. A tile picked up there only scrolls once it is moved further that way. */
    private fun steer(at: Offset, from: Offset) {
        val left = at.x < edgeZone
        val right = at.x > listState.layoutInfo.viewportSize.width - edgeZone
        if (!left && !right) leftEdges = true
        val direction = when {
            left && (leftEdges || at.x < from.x - slop) -> -1
            right && (leftEdges || at.x > from.x + slop) -> 1
            else -> 0
        }
        scroller.dragScroll(direction, scrollSpeed, onStep)
    }

    private val onStep: () -> Unit = { retarget() }

    /** The finger is up. Not moved: the tile's menu. On another cell: one save. On its own cell: nothing. */
    private fun release() {
        val dragged = tile ?: return
        val now = input ?: return
        val drop = step?.takeIf { target != dragged.start }
        end()
        if (!moved) {
            pins = null
            now.onHold(dragged.key, boundsOf(dragged.key))
        } else if (drop == null) {
            pins = null
        } else {
            publishJob?.cancel()
            publishJob = scope.launch {
                delay(DRAG_PUBLISH_TIMEOUT_MS)
                pins = null
            }
            now.onDrop(dragged.key, drop.pins)
        }
    }

    /** The tile goes back to where it was picked up, and nothing is saved. */
    fun cancel() {
        if (heldKey == null) return
        end()
        pins = null
    }

    private fun end() {
        heldKey = null
        scroller.dragScroll(0, scrollSpeed, onStep)
        scope.launch {
            if (input?.animated == true) {
                animate(0f, 1f, animationSpec = tween(TILE_MOVE_DURATION_MS, easing = TILE_MOVE_EASING)) { value, _ ->
                    settled.floatValue = value
                }
            }
            tile = null
        }
    }

    /** Where the dragged tile is drawn in the grid's box. Read it in a layer block. */
    fun corner(key: String): Offset {
        val finger = Offset(x.floatValue, y.floatValue)
        val share = settled.floatValue
        if (share == 0f) return finger
        val place = scroller.geometry?.place(key) ?: return finger
        val home = Offset(scroller.screenX(place.left), tilesTop + place.top)
        return finger + (home - finger) * share
    }

    /** Window bounds of a tile at rest, as a long press on it reports them. */
    private fun boundsOf(key: String): Rect {
        val place = scroller.geometry?.place(key) ?: return Rect.Zero
        val area = box?.takeIf { it.isAttached } ?: return Rect.Zero
        val corner = Offset(scroller.screenX(place.left), tilesTop + place.top) + area.positionInWindow()
        return Rect(corner, Size(place.width.toFloat(), place.height.toFloat())).intersect(area.boundsInWindow())
    }

    /**
     * Before the tiles and the row see each event, and without taking any until a tile is lifted: until then a tap, a swipe
     * or a fling are theirs. After that it takes them all, so there is no click, no long press and no scroll by the finger.
     */
    suspend fun detect(scope: PointerInputScope) = with(scope) {
        slop = viewConfiguration.touchSlop
        edgeZone = DRAG_EDGE_ZONE.toPx()
        scrollSpeed = DRAG_SCROLL_SPEED.toPx()
        tilesTop = (GRID_CONTENT_PADDING.calculateTopPadding().roundToPx() + SECTION_TITLE_BAND.roundToPx()).toFloat()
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
                // Also when the detector goes away, with the move mode.
                cancel()
                ownsTouch = false
            }
        }
    }
}

/** The touch side of [TileDrag], for the box that holds the row and the dragged tile. Only in move mode. */
internal fun Modifier.tileDrag(drag: TileDrag): Modifier =
    onPlaced { drag.box = it }.pointerInput(drag) { drag.detect(this) }

/** Draws the dragged tile above the row, with the look of a held tile. Composed once per drag. It takes no focus. */
@Composable
internal fun DraggedTileLayer(drag: TileDrag, grid: GridContent, backgroundOf: (key: String) -> Color) {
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
                    pieceEffects = remember { DraggedEffects(drag, dragged.key) },
                )
            }
        }
    }
}

/** The dragged tile above the row: always shown, at the finger. */
private class DraggedEffects(private val drag: TileDrag, private val key: String) : TileEffects(reveal = null, motions = null, key = key) {
    override fun shownAmount(): Float = 1f

    override fun onFocusChanged(focused: Boolean) = Unit

    override fun slide(): Offset = drag.corner(key)
}

/** The tile in the row while [DraggedTileLayer] draws it: it keeps its place and is not drawn. */
internal object HiddenTileEffects : TileEffects(reveal = null, motions = null, key = "") {
    override fun shownAmount(): Float = 0f

    override fun onFocusChanged(focused: Boolean) = Unit
}
