package com.example.launchermetro.ui.tiles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * True while the lazy group that holds a tile is on screen (in the visible items, not in the cache window).
 * Tiles composed ahead or behind the screen (see the grid's cache window) read false, so they run no timers and
 * no collectors until they scroll into view. Defaults to true for tiles composed outside the grid.
 */
internal val LocalTileVisible = compositionLocalOf { true }

/**
 * The tile's [TileEffects] while the right-edge effect or the move slides are switched on; null (no effect, no
 * reads) otherwise and outside the grid.
 */
internal val LocalTileEffects = compositionLocalOf<TileEffects?> { null }

/**
 * Effects of one tile, read only in its layer block. They are independent: [reveal] is the tile's right-edge
 * state, or null when that effect is off; [motions] has the last move slide, or is null when slides are off. The slide
 * is read from there, so a new one does not recompose the tiles. [entrance] is null when there is none to play.
 */
internal open class TileEffects(
    private val reveal: TileReveal?,
    private val motions: TileMotionTracker?,
    private val key: String,
    private val entrance: GridEntrance? = null,
) {
    /** How much of the entrance of the home screen the tile has done: 1 at rest. */
    fun entranceAmount(): Float = entrance?.tileAmount(key) ?: 1f

    /** 1 when the tile is shown, 0 when it is hidden, in between only during a transition. */
    open fun shownAmount(): Float = reveal?.amount?.floatValue ?: 1f

    /** Called by the tile when it gains or loses focus. */
    open fun onFocusChanged(focused: Boolean) {
        reveal?.focused = focused
        reveal?.onFocusChange?.invoke()
    }

    /** Distance from the tile's place to where it is drawn during a move. Zero at rest. */
    open fun slide(): Offset = motions?.motion?.offsetOf(key) ?: Offset.Zero

    /** Size of the tile's frame while it grows or shrinks, or null at rest (and when it did not change size). */
    fun frame(size: Size): Size? = motions?.motion?.frameOf(key, size)
}

/**
 * Right-edge state of one tile. [shown] is the side of the threshold it is on; it changes only when the tile
 * crosses. [amount] is what is drawn and follows [shown], at once or with a timed transition. Starts hidden.
 */
internal class TileReveal {
    val amount = mutableFloatStateOf(0f)
    var shown = false
    var focused = false

    /** True while the tile resizes and its reveal scroll runs: it stays fully shown, whatever the edge rule says. */
    var hold = false

    /** Called when [focused] changes, so the edge is evaluated again (titles depend on it). Set by [TileEdge]. */
    var onFocusChange: (() -> Unit)? = null
    var transition: Job? = null
}

/**
 * Place of a tile for the right edge: its lazy item, and its left edge inside that item and width, in pixels. [shownWidth]
 * is how much of it counts as whole: the width, or one cell for a tile on the first column of a section, so a section that
 * follows can be seen as soon as its first column is on screen.
 */
internal class EdgeTile(
    val key: String,
    val group: Int,
    val left: Int,
    val width: Int,
    val shownWidth: Int,
    val reveal: TileReveal,
)

/**
 * Right-edge state of one section title. [reveal] is as for a tile; [width] is the measured width in pixels of the
 * title text (0 until its first layout), written by the layout and read when the edge is evaluated.
 */
internal class TitleState {
    val reveal = TileReveal()

    /** State, so a new width evaluates the edge again; written only when it changes, read outside composition. */
    var width by mutableIntStateOf(0)
}

/** A section title for the right edge: the lazy item that holds it (the section's first group) and its state. */
internal class EdgeTitle(val group: Int, val state: TitleState)

/**
 * What the right-edge effect draws, for a tile or a title: [shown] is 1 when fully shown and 0 when hidden. Alpha
 * without an offscreen buffer, and a scale from [TILE_EDGE_HIDDEN_SCALE] to [scale] (the scale the caller already
 * has, such as the focus scale). One place for the tiles and the titles, so they look the same.
 */
internal fun GraphicsLayerScope.edgeFade(shown: Float, scale: Float = 1f) {
    val edgeScale = scale * (TILE_EDGE_HIDDEN_SCALE + (1f - TILE_EDGE_HIDDEN_SCALE) * shown)
    scaleX = edgeScale
    scaleY = edgeScale
    alpha = shown
    // Alpha without an offscreen buffer: the alpha goes to each draw op of the flat tile.
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** Adds the entrance of the home screen to what [edgeFade] set: [amount] is 0 before it and 1 in place. */
internal fun GraphicsLayerScope.entranceFade(amount: Float) {
    if (amount >= 1f) return
    alpha *= amount
    translationX += ENTRANCE_SLIDE.toPx() * (1f - amount)
}

/** How a tile gets to its new state. */
private enum class RevealMode {
    /** Timed transition from the current amount. */
    Transition,

    /** At once, but a transition that is already running is kept (or turned around). */
    Relayout,

    /** At once, always: the tile is off screen or is the moving one. */
    Jump,
}

/**
 * Right-edge effect of the grid: a tile cut by the right edge is hidden. It appears when at least
 * [TILE_EDGE_SHOW_FRACTION] of its width is inside, so practically all of it, and disappears below
 * [TILE_EDGE_HIDE_FRACTION]. A tile on the first column of a section only needs one cell inside (see
 * [EdgeTile.shownWidth]). Two exceptions, so a tile in use is never lost: a tile wider than the screen only has
 * to fill it, and the focused tile is shown once the list is still, even if a layout change left it cut.
 *
 * [evaluate] runs once per scroll step for the whole grid, outside composition, and starts a transition only for
 * the tiles that crossed. Tiles beyond the edge, such as those in the cache window, wait hidden. States are kept
 * by item key, so they survive a layout change and a tile moving to another lazy item.
 */
internal class TileEdge(private val listState: LazyListState, private val scope: CoroutineScope) {
    private var tiles: List<EdgeTile> = emptyList()
    private var reveals: Map<String, TileReveal> = emptyMap()
    private var titles: List<EdgeTitle> = emptyList()
    private var titleStates: Map<String, TitleState> = emptyMap()
    private val focusVersion = mutableIntStateOf(0)
    private val onFocusChange: () -> Unit = { focusVersion.intValue++ }

    /**
     * What besides the layout and the scroll changes the result of [evaluate]: focus moving between tiles and the
     * measured width of a title. Read in the snapshot flow of [rememberTileEdge], so each change evaluates once, with
     * no recomposition and no work at rest.
     */
    fun signal(): Int {
        var hash = focusVersion.intValue
        for (title in titles) hash = hash * 31 + title.state.width
        return hash
    }

    /** True until the first [evaluate] of a layout whose tiles take their state at once. */
    private var relayout = true

    /** Key of the tile in move mode, which is always shown. */
    var movingKey: String? = null

    /** The tile last dropped by touch, which has no focus: shown like the focused one even if the edge cuts it, or null. */
    var droppedKey: String? = null

    /** Edit mode is on (a tile may be held or not): empty sections are drawn as slots and their titles show with them. */
    var editing = false

    fun revealOf(key: String): TileReveal? = reveals[key]

    /** State of the title of section [sectionId], or null when it has none in this layout. */
    fun titleOf(sectionId: String): TitleState? = titleStates[sectionId]

    /**
     * Takes a new packed layout. Called in composition, just before the list is laid out with it. With [atOnce],
     * tiles take their state in the new layout directly; otherwise the ones that cross the edge play it.
     * The first layout is evaluated here when the list is already on screen (the effect was just switched on), so
     * no tile blinks. At launch there is nothing to compare with yet: tiles stay hidden until the first layout
     * pass is done, so a tile that starts cut is never drawn.
     */
    fun place(groups: List<SectionGroup>, metrics: GridMetrics, atOnce: Boolean): List<EdgeTile> {
        val first = tiles.isEmpty()
        val previousWidths = HashMap<String, Int>(tiles.size)
        for (tile in tiles) previousWidths[tile.key] = tile.width
        var resized = false
        val placed = ArrayList<EdgeTile>()
        val placedTitles = ArrayList<EdgeTitle>()
        val states = HashMap<String, TitleState>()
        groups.forEachIndexed { index, sectionGroup ->
            if (sectionGroup.title != null) {
                val state = titleStates[sectionGroup.sectionId] ?: TitleState()
                states[sectionGroup.sectionId] = state
                placedTitles += EdgeTitle(index, state)
            }
            for (column in sectionGroup.group.columns) {
                for (tile in column.tiles) {
                    val key = tile.item.key
                    val width = tile.span * metrics.pitch - metrics.gutter
                    placed += EdgeTile(
                        key = key,
                        group = index,
                        left = (tile.column - sectionGroup.group.firstColumn) * metrics.pitch,
                        width = width,
                        shownWidth = if (tile.column == 0) metrics.cell else width,
                        reveal = (reveals[key] ?: TileReveal()).also {
                            it.onFocusChange = onFocusChange
                            // Same tile, other width: held shown until its motion and the scroll to it are over.
                            val before = previousWidths[key]
                            if (before != null && before != width && !first) {
                                it.hold = true
                                resized = true
                            }
                        },
                    )
                }
            }
        }
        tiles = placed
        reveals = placed.associate { it.key to it.reveal }
        titles = placedTitles
        titleStates = states
        relayout = atOnce || first
        if (resized) releaseHolds()
        if (first) Snapshot.withoutReadObservation { evaluate() }
        return placed
    }

    private var holdJob: Job? = null

    /**
     * Clears the holds once the resize motion has run and the list is still, then evaluates the normal rule. A tile that
     * resizes is never faded or scaled out meanwhile, even while focus is off it (the menu closing) or the new bounds
     * cross the edge before the scroll catches up.
     */
    /**
     * Sets the move state. When the held tile changes (pick-up or drop), the section widths change and tiles slide past the
     * edge: the focused tile and the one picked up or dropped are held shown, like a resized tile.
     */
    fun setMode(key: String?, editing: Boolean) {
        if (key != movingKey) {
            for (tile in tiles) {
                if (tile.reveal.focused || tile.key == key || tile.key == movingKey) tile.reveal.hold = true
            }
            releaseHolds()
        }
        movingKey = key
        this.editing = editing
    }

    private fun releaseHolds() {
        holdJob?.cancel()
        holdJob = scope.launch {
            delay((TILE_MOVE_DURATION_MS + TILE_RESIZE_HOLD_MARGIN_MS).toLong())
            snapshotFlow { listState.isScrollInProgress }.first { !it }
            for (tile in tiles) tile.reveal.hold = false
            evaluate()
        }
    }

    /** Compares every tile with the list's current layout and starts what changed. */
    fun evaluate() {
        val info = listState.layoutInfo
        val items = info.visibleItemsInfo
        if (items.isEmpty()) return
        val firstGroup = items.first().index
        val still = !listState.isScrollInProgress
        val onScreenMode = if (relayout) RevealMode.Relayout else RevealMode.Transition
        for (tile in tiles) {
            val position = tile.group - firstGroup
            when {
                tile.key == movingKey || position < 0 -> tile.reveal.set(shown = true, RevealMode.Jump)
                tile.reveal.hold && position <= items.lastIndex -> tile.reveal.set(shown = true, RevealMode.Jump)
                position > items.lastIndex -> tile.reveal.set(shown = false, RevealMode.Jump)
                else -> {
                    val inside = info.viewportEndOffset - (items[position].offset + tile.left)
                    val threshold = if (tile.reveal.shown) TILE_EDGE_HIDE_FRACTION else TILE_EDGE_SHOW_FRACTION
                    // Measured without the start padding, so a very wide tile also counts at the start of the list.
                    val needed = minOf(tile.shownWidth, info.viewportEndOffset) * threshold
                    tile.reveal.set(shown = inside >= needed || (still && (tile.reveal.focused || tile.key == droppedKey)), onScreenMode)
                }
            }
        }
        evaluateTitles(items, onScreenMode, still)
        relayout = false
    }

    /**
     * Titles follow the same rule as tiles, judged by the visible text: a title is shown while its whole text is
     * inside (with the same hysteresis as a tile) and the group below it has a shown tile or the focused one. So it
     * never shows above hidden tiles, and it hides when its text is cut by the right edge. In move mode the text
     * rule is dropped: it follows the tiles.
     */
    private fun evaluateTitles(items: List<LazyListItemInfo>, mode: RevealMode, still: Boolean) {
        if (titles.isEmpty()) return
        val info = listState.layoutInfo
        val firstGroup = items.first().index
        for (title in titles) {
            val state = title.state
            val position = title.group - firstGroup
            val groupShown = tiles.any { it.group == title.group && it.reveal.shown }
            val groupFocused = tiles.any { it.group == title.group && it.reveal.focused }
            val groupHasTiles = tiles.any { it.group == title.group }
            when {
                position < 0 -> state.reveal.set(shown = true, RevealMode.Jump)
                position > items.lastIndex -> state.reveal.set(shown = false, RevealMode.Jump)
                // An empty section is drawn as its slot only in move mode: its title goes with the slot.
                movingKey != null || editing -> state.reveal.set(shown = groupShown || !groupHasTiles, mode)
                // Not measured yet: keep the state until the layout has written the text width.
                state.width <= 0 -> Unit
                else -> {
                    val inside = info.viewportEndOffset - items[position].offset
                    val threshold = if (state.reveal.shown) TILE_EDGE_HIDE_FRACTION else TILE_EDGE_SHOW_FRACTION
                    val fits = inside >= minOf(state.width, info.viewportEndOffset) * threshold
                    // The focused tile is shown once the list is still, even if cut (see above); its title goes with it.
                    state.reveal.set(shown = (fits && groupShown) || (still && groupFocused), mode)
                }
            }
        }
    }

    private fun TileReveal.set(shown: Boolean, mode: RevealMode) {
        val goal = if (shown) 1f else 0f
        val running = transition?.isActive == true
        if (mode == RevealMode.Transition || (mode == RevealMode.Relayout && running)) {
            if (this.shown == shown) return
            this.shown = shown
            transition?.cancel()
            transition = scope.launch {
                animate(
                    initialValue = amount.floatValue,
                    targetValue = goal,
                    animationSpec = tween(durationMillis = TILE_EDGE_DURATION_MS, easing = TILE_EDGE_EASING),
                ) { value, _ -> amount.floatValue = value }
            }
        } else {
            this.shown = shown
            if (running) transition?.cancel()
            amount.floatValue = goal
        }
    }
}

/**
 * The grid's [TileEdge], kept up to date with the layout and the scroll. Call it only while the effect is on.
 * [atOnce] is read when the layout changes: see [TileEdge.place].
 */
@Composable
internal fun rememberTileEdge(
    listState: LazyListState,
    groups: List<SectionGroup>,
    metrics: GridMetrics,
    movingKey: String?,
    editing: Boolean,
    atOnce: Boolean,
): TileEdge {
    val scope = rememberCoroutineScope()
    val edge = remember(listState, scope) { TileEdge(listState, scope) }
    val placed = remember(edge, groups, metrics) { edge.place(groups, metrics, atOnce) }
    SideEffect { edge.setMode(movingKey, editing) }
    // After the layout pass of a new layout, and when a move starts or ends.
    LaunchedEffect(edge, placed, movingKey, editing) { edge.evaluate() }
    // Every scroll step, and when the scroll starts or stops, without recomposition.
    LaunchedEffect(edge) {
        snapshotFlow { Triple(listState.layoutInfo, listState.isScrollInProgress, edge.signal()) }
            .collect { edge.evaluate() }
    }
    return edge
}

/**
 * One layout change: every tile and section (title and slots, by [sectionMoveKey]) in [starts] slides from that offset to
 * its own place, every tile in [sizeStarts] grows or shrinks from its old size, and [pieces] are what the new layout no
 * longer draws (see [RemovedTiles]). One progress value is shared by all. [run] plays it once and then lets go of everything.
 */
internal class TileMotion(
    private var starts: Map<String, Offset>,
    /** Old size (width, height in pixels) of the tiles that changed size. */
    private var sizeStarts: Map<String, Offset> = emptyMap(),
    pieces: List<LayoutPiece> = emptyList(),
) {
    private val progress = Animatable(0f)

    var pieces: List<LayoutPiece> = pieces
        private set

    /** State, read only by [RemovedTiles]: it turns false at the end, and their content is dropped. */
    var showsPieces: Boolean by mutableStateOf(pieces.isNotEmpty())
        private set

    /** Plain field: the last progress step already draws every tile in place, so nobody needs to be told. */
    var finished = false
        private set

    /** How visible [piece] is now. */
    fun amountOf(piece: LayoutPiece): Float = when {
        !piece.fades -> piece.amount
        finished -> 0f
        else -> piece.amount * (1f - progress.value)
    }

    fun offsetOf(key: String): Offset {
        if (finished) return Offset.Zero
        val start = starts[key] ?: return Offset.Zero
        return start * (1f - progress.value)
    }

    /**
     * The frame of tile [key] when it is [size] at rest: from its old size to [size] while this runs, anchored at its
     * top-left corner (which slides from the old place with [offsetOf]). Null when it has not changed size or the
     * motion is over. The content is laid out at [size] and clipped to this frame, so nothing is stretched.
     */
    fun frameOf(key: String, size: Size): Size? {
        if (finished) return null
        val start = sizeStarts[key] ?: return null
        val t = progress.value
        return Size(start.x + (size.width - start.x) * t, start.y + (size.height - start.y) * t)
    }

    suspend fun run() {
        progress.animateTo(1f, tween(durationMillis = TILE_MOVE_DURATION_MS, easing = TILE_MOVE_EASING))
        finished = true
        showsPieces = false
        starts = emptyMap()
        sizeStarts = emptyMap()
        pieces = emptyList()
    }
}

/**
 * Remembers the last packed layout and builds the [TileMotion] to the next one. [update] is called in
 * composition when the layout changes, so the first frame of the new layout already draws every tile at its
 * old place. Plain fields, except [motion].
 *
 * Places are logical (from the packed layout, not from the window), so scrolling does not change them and they
 * survive a tile moving to another lazy item.
 */
internal class TileMotionTracker {
    /** State, read in the layer block of the tiles: a new motion redraws them without recomposing them. */
    var motion: TileMotion? by mutableStateOf(null)
        private set
    private var layout: GridGeometry? = null
    private var lastShift: ScrollShift? = null
    private var wasMoving = false

    /**
     * Records the new layout. Returns the motion to it, or null when no tile changes place or size, or the grid's
     * sizes changed. Layout changes of move mode are animated (while [moving], and the one that ends it, which takes
     * away the empty columns shown for the move), and so are a tile that changes size and the removal of a tile, which
     * also makes a change that comes before the end of another one go on from what is drawn. Anything else (first load, new
     * icons, another language) is not. [shift] is what the scroll position did at this layout change (see
     * [GridScroller.onLayout]): it is taken off, so only tiles whose place on screen changes slide.
     */
    fun update(
        new: GridGeometry,
        moving: Boolean,
        shift: ScrollShift?,
    ): TileMotion? {
        val old = layout
        val animated = moving || wasMoving
        wasMoving = moving
        // A shift belongs to one layout change: when something else changed, it has been used already.
        val fresh = shift?.takeIf { it !== lastShift }
        val scrolled = fresh?.pixels ?: 0
        lastShift = shift
        val running = motion?.takeIf { !it.finished }
        // Nothing moved (new icons, a pick-up that adds no column): what is running goes on.
        if (old != null && scrolled == 0 && old.hasSamePlaces(new)) {
            layout = new
            return running
        }
        // A tile that changed size animates too, outside move mode, and the tiles it displaces slide.
        val resized = old != null && new.places.any { (key, place) -> old.places[key]?.hasSameSize(place) == false }
        val removed = old != null && old.losesTiles(new)
        val next = if ((animated || resized || removed || running != null) && old != null && old.metrics == new.metrics) {
            // Not observed: the running progress must not recompose the grid.
            Snapshot.withoutReadObservation { motionBetween(old, new, scrolled, fresh.takeIf { removed }, running) }
        } else {
            null
        }
        motion = next
        layout = new
        return next
    }

    /** Forgets the last layout, while move slides are off. */
    fun clear() {
        layout = null
        lastShift = null
        motion = null
        wasMoving = false
    }

    private fun GridPlace.hasSameSize(other: GridPlace): Boolean = width == other.width && height == other.height

    private fun motionBetween(old: GridGeometry, new: GridGeometry, scrolled: Int, removal: ScrollShift?, running: TileMotion?): TileMotion? {
        val starts = HashMap<String, Offset>()
        val sizeStarts = HashMap<String, Offset>()
        old.forEachMove(new, scrolled) { key, dx, dy ->
            // What is still on its way continues from where it is drawn now.
            val start = Offset(dx.toFloat(), dy.toFloat()) + (running?.offsetOf(key) ?: Offset.Zero)
            if (start != Offset.Zero) starts[key] = start
        }
        for ((key, place) in new.places) {
            val before = old.places[key] ?: continue
            if (!before.hasSameSize(place)) sizeStarts[key] = Offset(before.width.toFloat(), before.height.toFloat())
        }
        val pieces = ArrayList<LayoutPiece>()
        // Tiles removed just before go on fading from what is left of them, unless they came back.
        running?.pieces?.forEach {
            val back = if (it.tile != null) it.key in new.places else new.sectionLeft(it.sectionId) != null
            if (it.fades && !back) {
                pieces += LayoutPiece(it.key, it.sectionId, it.tile, it.title, it.left + scrolled, it.top, fades = true, amount = running.amountOf(it))
            }
        }
        if (removal != null) {
            pieces += old.piecesLeft(
                new = new,
                scrolled = scrolled,
                position = removal.position,
                window = removal.window,
                offsetX = { running?.offsetOf(it)?.x?.roundToInt() ?: 0 },
                offsetY = { running?.offsetOf(it)?.y?.roundToInt() ?: 0 },
            )
        }
        return if (starts.isEmpty() && sizeStarts.isEmpty() && pieces.isEmpty()) null else TileMotion(starts, sizeStarts, pieces)
    }
}
