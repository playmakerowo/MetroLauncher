package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * Turns off the scroll that Compose adds by itself whenever a tile takes focus. On Android TV its default brings every
 * focused tile to 30% of the width, so each key press moved the whole screen. [GridScroller] is the only one that scrolls.
 */
@OptIn(ExperimentalFoundationApi::class)
internal val NoBringIntoView = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

/**
 * What a layout change did to the scroll position, in pixels, and the [position] after it. One object per change, see
 * [TileMotionTracker.update].
 */
internal class ScrollShift(val pixels: Int, val position: Int, val window: GridWindow)

/**
 * The only code that scrolls the grid, apart from the user's finger.
 * - [reveal]: a tile or slot is in use. In another section the row goes to that section's resting position. In the same
 *   one it does not move, unless the section is wider than the screen (see [GridGeometry.scrollToShow]). One movement; a
 *   new target takes it over.
 * - [onLayout]: the layout changed. The scroll position changes with it, so what is in use stays at its place.
 * - [dragScroll]: a tile is dragged by touch near an edge. [hold] first drops any movement of the other kind.
 *
 * Plain fields, not state: nothing here is read in composition. Frames run before the composition and the layout of the
 * same frame, so [geometry] always matches the list's position there.
 */
internal class GridScroller(private val listState: LazyListState, private val scope: CoroutineScope) {
    /** With [toRest], goes where entering the tile's section would go, also when it is the same section. */
    private class Request(
        val key: String,
        val direction: Int,
        val smooth: Boolean,
        val delayFrames: Int,
        val toRest: Boolean = false,
    )

    /**
     * Where the row is going: [position], decided once and not on every frame, so a movement is not cut short when the
     * tile comes into view. Only a new layout changes it. [entering] is set when the tile is in another section than before.
     */
    private class Goal(val key: String, val entering: Boolean, val direction: Int, val smooth: Boolean, var position: Int)

    /** The last layout given to [onLayout]. */
    var geometry: GridGeometry? = null
        private set
    private var request: Request? = null
    private var goal: Goal? = null
    private var job: Job? = null

    /** Section of the last revealed tile. Null until the first one, which never counts as a change of section. */
    private var sectionId: String? = null

    /** The running scroll was stopped by [onLayout], not by the user: it goes on from the new position. */
    private var interruptedByLayout = false

    /** Focus landed here and nothing had to move. It counts as in use only if something is done with it next. */
    private var landedKey: String? = null

    /** The tile or slot last shown, and where it was drawn then: while that does not change, nothing has to move. */
    private var settledKey: String? = null
    private var settledLeft = 0
    private var settledWidth = 0

    /** Last key given to [reveal] and its column, to know which way a held tile moves. */
    private var usedKey: String? = null
    private var usedColumn = 0

    /**
     * The tile or slot [key] is in use: scrolls to it if it must be, without [smooth] at once. [from] is the one a key
     * press left; with [held] the tile itself was moved. When nothing has to move this only compares numbers: no
     * coroutine, no frame, no state write.
     *
     * With [stay] nothing moves while the tile is completely on screen, also when its section is not the last one used: a
     * finger chose the tile or the view. Its section is the one in use from then on.
     */
    fun reveal(key: String, smooth: Boolean = true, from: String? = null, held: Boolean = false, stay: Boolean = false) {
        val place = geometry?.place(key)
        if (stay && place != null && isWhole(key)) {
            // Also drops a scroll to what the system focused just before.
            hold()
            landedKey = null
            usedKey = key
            usedColumn = place.column
            sectionId = place.sectionId
            settle(key)
            return
        }
        // A request of this same frame that is not under way yet already knows where the movement began.
        val waiting = request?.let { it.delayFrames == 0 } == true
        if (!waiting) {
            val origin = if (from != null) geometry?.place(from) else if (landedKey == key) place else null
            if (origin != null) sectionId = origin.sectionId
        }
        landedKey = null
        var direction = 0
        if (place != null) {
            if (from != null) {
                direction = geometry?.place(from)?.let { directionOf(it, place) } ?: 0
            } else if (held && key == usedKey) {
                direction = place.column.compareTo(usedColumn)
            }
            usedKey = key
            usedColumn = place.column
        }
        if (place != null && goal == null && isShown(key, place, direction)) {
            if (request != null) {
                request = null
                job?.cancel()
            }
            sectionId = place.sectionId
            settle(key)
            return
        }
        start(Request(key, direction, smooth, delayFrames = 0))
    }

    /**
     * The held tile [key] gets its focus back. When the row was scrolled away from it meanwhile (by the user's finger),
     * the row returns to the resting position of its section; otherwise this is [reveal].
     */
    fun recover(key: String, smooth: Boolean) {
        val layout = geometry
        val place = layout?.place(key)
        if (place == null || goal != null || (key == settledKey && place.left - positionIn(layout) == settledLeft)) {
            reveal(key, smooth)
        } else {
            start(Request(key, direction = 0, smooth, delayFrames = 0, toRest = true))
        }
    }

    /** -1 or 1 when [to] is beside [from], 0 when they share a column. */
    private fun directionOf(from: GridPlace, to: GridPlace): Int = when {
        to.left >= from.right -> 1
        to.right <= from.left -> -1
        else -> 0
    }

    /**
     * Focus landed on [key] without a key press of the grid (from the top bar, or given by the system while a panel closes
     * or a tile is composed again). When it must scroll, waits a few frames: a focus restore, which calls [reveal],
     * replaces it.
     */
    fun onFocusLanded(key: String) {
        if (request?.key == key || goal?.key == key) return
        val place = geometry?.place(key)
        if (place != null && goal == null && request == null && isShown(key, place, direction = 0)) {
            landedKey = key
            return
        }
        landedKey = null
        start(Request(key, direction = 0, smooth = true, delayFrames = SCROLL_FOCUS_SETTLE_FRAMES))
    }

    private fun isWhole(key: String): Boolean {
        val layout = geometry ?: return false
        return layout.isWhole(key, positionIn(layout), window() ?: return false)
    }

    /** True when showing [key] needs no scroll from the current position. */
    private fun isShown(key: String, place: GridPlace, direction: Int): Boolean {
        val layout = geometry ?: return false
        val window = window() ?: return false
        val position = positionIn(layout)
        val changed = sectionId != null && sectionId != place.sectionId
        // Same place on screen as when it was shown: a layout change around it (move mode) is no reason to move.
        if (!changed && key == settledKey && place.left - position == settledLeft && place.width == settledWidth) return true
        return layout.scrollToShow(key, changed, direction, position, window) == position
    }

    private fun settle(key: String) {
        val layout = geometry ?: return
        val place = layout.place(key) ?: return
        settledKey = key
        settledLeft = place.left - positionIn(layout)
        settledWidth = place.width
    }

    private fun start(next: Request) {
        request = next
        if (job?.isActive != true) job = scope.launch { run() }
    }

    /**
     * Takes the geometry of a new layout. Called in composition, before the row is measured with it. When the items
     * change, asks the list for the position that keeps [anchorKey] in place (see [GridGeometry.anchorShift]), only
     * limited by the ends of the content, for that same measure pass. Null when there was no layout before.
     *
     * [nextKey] is the tile or slot that takes the focus of a removed one, in the same section or, with [entering], in
     * another: the position is then already the one its [reveal] wants, so the removal is a single movement.
     */
    fun onLayout(new: GridGeometry, anchorKey: String?, nextKey: String? = null, entering: Boolean = false): ScrollShift? = Snapshot.withoutReadObservation {
        val old = geometry
        geometry = new
        val window = window()
        if (old == null || window == null) return@withoutReadObservation null
        val before = positionIn(old)
        if (old.hasSameItems(new) && nextKey == null) return@withoutReadObservation ScrollShift(0, before, window)
        var after = (before + old.anchorShift(new, anchorKey, before, window)).coerceIn(0, new.maxScroll(window))
        if (nextKey != null) {
            val shown = new.scrollToShow(nextKey, entering, direction = 0, after, window)
            if (shown != GridGeometry.NOT_PLACED) after = shown
        }
        // The goal moves with the content, and then follows the rule in the new layout.
        goal?.let {
            it.position = new.scrollToShow(it.key, it.entering, it.direction, it.position + after - before, window)
            if (it.position == GridGeometry.NOT_PLACED) goal = null
        }
        interruptedByLayout = listState.isScrollInProgress && goal != null
        val item = new.itemAt(after)
        listState.requestScrollToItem(item, after - new.scrollAt(item, 0))
        ScrollShift(after - before, after, window)
    }

    private var dragDirection = 0
    private var dragJob: Job? = null

    /** A finger takes the grid: whatever was scrolling, or about to, stops here. */
    fun hold() {
        request = null
        goal = null
        job?.cancel()
    }

    /**
     * Scrolls toward [direction] (-1 or 1) at a steady [pixelsPerSecond] until it is called with 0 or the content ends,
     * and calls [onStep] after each step. Calling it again while it runs only changes the direction. It has the priority of
     * a finger, so a layout change during the drag does not stop it.
     */
    fun dragScroll(direction: Int, pixelsPerSecond: Float, onStep: () -> Unit) {
        dragDirection = if (canScroll(direction)) direction else 0
        if (dragDirection == 0 || dragJob?.isActive == true) return
        dragJob = scope.launch {
            listState.scroll(MutatePriority.UserInput) {
                var previous = withFrameNanos { it }
                while (dragDirection != 0) {
                    withFrameNanos { now ->
                        val seconds = ((now - previous) / NANOS_PER_SECOND).coerceAtMost(DRAG_SCROLL_MAX_FRAME_SECONDS)
                        previous = now
                        scrollBy(dragDirection * pixelsPerSecond * seconds)
                        onStep()
                        if (!canScroll(dragDirection)) dragDirection = 0
                    }
                }
            }
        }
    }

    private fun canScroll(direction: Int): Boolean = when {
        direction < 0 -> listState.canScrollBackward
        direction > 0 -> listState.canScrollForward
        else -> false
    }

    /** The content x drawn at [x] of the row's window now: the opposite of [screenX]. */
    fun contentX(x: Float): Float {
        val layout = geometry ?: return 0f
        return x + positionIn(layout) - listState.layoutInfo.beforeContentPadding
    }

    /** Where content x [left] is drawn in the row's window now. Read it in a layer block: it follows the scroll. */
    fun screenX(left: Int): Float {
        val layout = geometry ?: return 0f
        return (left - positionIn(layout) + listState.layoutInfo.beforeContentPadding).toFloat()
    }

    private var lastWindow: GridWindow? = null

    /** Null before the first layout pass. The same object while the sizes are the same. */
    private fun window(): GridWindow? {
        val info = listState.layoutInfo
        if (info.visibleItemsInfo.isEmpty()) return null
        val width = info.viewportSize.width
        lastWindow?.let {
            if (it.width == width && it.padStart == info.beforeContentPadding && it.padEnd == info.afterContentPadding) return it
        }
        return GridWindow(width, info.beforeContentPadding, info.afterContentPadding).also { lastWindow = it }
    }

    private fun positionIn(geometry: GridGeometry): Int =
        geometry.scrollAt(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)

    /** Makes the last request the goal, once its delay is over. */
    private fun adoptRequest() {
        val next = request ?: return
        if (next.delayFrames > 0) {
            request = Request(next.key, next.direction, next.smooth, next.delayFrames - 1, next.toRest)
            return
        }
        request = null
        val layout = geometry ?: return
        val place = layout.place(next.key) ?: return
        val window = window() ?: return
        val entering = next.toRest || (sectionId != null && sectionId != place.sectionId)
        sectionId = place.sectionId
        // Judged from where the row is going, so a press during a movement never leaves it half done.
        val base = goal?.position ?: positionIn(layout)
        val position = layout.scrollToShow(next.key, entering, next.direction, base, window)
        goal = Goal(next.key, entering, next.direction, next.smooth, position)
    }

    private suspend fun run() {
        while (request != null || goal != null) {
            withFrameNanos { adoptRequest() }
            val current = goal
            if (current == null || current.position == geometry?.let(::positionIn)) {
                if (current != null) settle(current.key)
                goal = null
                continue
            }
            interruptedByLayout = false
            try {
                scrollToGoal()
                goal?.let { settle(it.key) }
                goal = null
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                // The user's finger wins: the goal is dropped.
                if (!interruptedByLayout) goal = null
            }
        }
    }

    /**
     * One ease-out movement of [GRID_SCROLL_DURATION_MS]. When the goal changes, the movement goes on to the new one from
     * where it is, with a new time. Each step is a share of what is left, so it ends exactly there.
     */
    private suspend fun scrollToGoal() {
        val timeScale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        val durationNanos = GRID_SCROLL_DURATION_MS * NANOS_PER_MS * timeScale
        listState.scroll {
            var aim = GridGeometry.NOT_PLACED
            var startNanos = 0L
            var previousNanos = 0L
            var eased = 0f
            var moving = true
            while (moving) {
                withFrameNanos { now ->
                    adoptRequest()
                    val target = goal?.position
                    val layout = geometry
                    if (target == null || layout == null) {
                        moving = false
                        return@withFrameNanos
                    }
                    if (target != aim) {
                        startNanos = if (aim == GridGeometry.NOT_PLACED) now else previousNanos
                        eased = 0f
                        aim = target
                    }
                    previousNanos = now
                    val time = if (goal?.smooth != true || durationNanos <= 0f) 1f else ((now - startNanos) / durationNanos).coerceIn(0f, 1f)
                    val next = GRID_SCROLL_EASING.transform(time)
                    val left = (target - positionIn(layout)).toFloat()
                    val step = if (time >= 1f) left else left * (next - eased) / (1f - eased)
                    eased = next
                    if (step != 0f) scrollBy(step)
                    moving = time < 1f
                }
            }
        }
    }
}

private const val NANOS_PER_MS = 1_000_000f
private const val NANOS_PER_SECOND = 1_000_000_000f
