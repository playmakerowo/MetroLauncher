package com.example.launchermetro.ui.tiles

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Pixel sizes of the portrait grid, built once per cell size and density. */
internal class PortraitMetrics(
    /** Space left of the first column. */
    val side: Float,
    val cell: Float,
    /** Cell plus gutter. */
    val pitch: Float,
    val gutter: Float,
    /** Height of the subtitle band, reserved only on the first group of a section. */
    val band: Float,
    /** Extra space after the last group of a section that another section follows. */
    val trailing: Float,
) {
    override fun equals(other: Any?): Boolean =
        other is PortraitMetrics && side == other.side && cell == other.cell && pitch == other.pitch &&
            gutter == other.gutter && band == other.band && trailing == other.trailing

    override fun hashCode(): Int = ((side * 31 + cell) * 31 + pitch).hashCode()
}

/** Place of every tile in the whole list (not the window), so it does not change with the scroll. */
internal fun portraitPositions(groups: List<PortraitGroup>, m: PortraitMetrics): Map<String, Offset> {
    val result = HashMap<String, Offset>()
    var top = 0f
    for (group in groups) {
        val band = if (group.title != null) m.band else 0f
        for (tile in group.tiles) {
            result[tile.item.key] = Offset(m.side + tile.column * m.pitch, top + band + (tile.row - group.firstRow) * m.pitch)
        }
        val trailing = if (group.endsSection) m.trailing else 0f
        top += band + group.rows * m.pitch - m.gutter + trailing + m.gutter
    }
    return result
}

/** Tile of the portrait list for the bottom edge: its lazy item, its top inside that item and its height, in pixels. */
private class PortraitEdgeTile(val key: String, val group: Int, val top: Float, val height: Float, val reveal: TileReveal)

/**
 * Bottom-edge effect of the portrait grid (R88), the vertical twin of [TileEdge]: a tile cut by the top of the navigation
 * bar is hidden. It appears when at least [TILE_EDGE_SHOW_FRACTION] of its height is above the bar and disappears below
 * [TILE_EDGE_HIDE_FRACTION], with the same timed fade and scale ([TILE_EDGE_DURATION_MS]). The focused tile is shown once the
 * list is still. Nothing happens at the top edge. Section titles follow the same rule by their own band.
 *
 * [evaluate] runs once per scroll step, outside composition, and starts a transition only for what crossed. States are kept
 * by item key. The edge is the list height minus [PortraitMemory.bottomInset], or the bottom of the list when that is 0.
 */
internal class PortraitEdge(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val memory: PortraitMemory,
) {
    private var tiles: List<PortraitEdgeTile> = emptyList()
    private var reveals: Map<String, TileReveal> = emptyMap()
    private var titles: List<Pair<Int, TitleState>> = emptyList()
    private var titleStates: Map<String, TitleState> = emptyMap()
    private var metrics: PortraitMetrics? = null
    private val focusVersion = mutableIntStateOf(0)
    private val onFocusChange: () -> Unit = { focusVersion.intValue++ }

    /** True until the first [evaluate] of a layout, whose tiles take their state at once. */
    private var relayout = true

    /** What besides the layout and the scroll changes the result of [evaluate]: focus, and the measured inset. */
    fun signal(): Int = focusVersion.intValue * 31 + memory.bottomInset

    fun revealOf(key: String): TileReveal? = reveals[key]

    fun titleOf(sectionId: String): TitleState? = titleStates[sectionId]

    /** True when the tile is hidden by the edge now: it takes no taps. */
    fun isHidden(key: String): Boolean = reveals[key]?.shown == false

    /** Takes a new packed layout, called in composition before the list is laid out with it. */
    fun place(groups: List<PortraitGroup>, m: PortraitMetrics): Any {
        val first = tiles.isEmpty()
        val placed = ArrayList<PortraitEdgeTile>()
        val placedTitles = ArrayList<Pair<Int, TitleState>>()
        val states = HashMap<String, TitleState>()
        groups.forEachIndexed { index, group ->
            val band = if (group.title != null) m.band else 0f
            if (group.title != null) {
                val state = titleStates[group.sectionId] ?: TitleState()
                states[group.sectionId] = state
                placedTitles += index to state
            }
            for (slot in group.slots) {
                val key = slotKey(group.sectionId, slot.column, slot.row)
                placed += PortraitEdgeTile(
                    key = key,
                    group = index,
                    top = band + (slot.row - group.firstRow) * m.pitch,
                    height = m.cell,
                    reveal = (reveals[key] ?: TileReveal()).also { it.onFocusChange = onFocusChange },
                )
            }
            for (tile in group.tiles) {
                val key = tile.item.key
                placed += PortraitEdgeTile(
                    key = key,
                    group = index,
                    top = band + (tile.row - group.firstRow) * m.pitch,
                    height = tile.rowSpan * m.pitch - m.gutter,
                    reveal = (reveals[key] ?: TileReveal()).also { it.onFocusChange = onFocusChange },
                )
            }
        }
        // Another cell size (a rotation): nothing to animate from.
        relayout = first || metrics != m
        metrics = m
        tiles = placed
        reveals = placed.associate { it.key to it.reveal }
        titles = placedTitles
        titleStates = states
        if (first) Snapshot.withoutReadObservation { evaluate() }
        return placed
    }

    /** Compares every tile with the list's current layout and starts what changed. */
    fun evaluate() {
        val info = listState.layoutInfo
        val items = info.visibleItemsInfo
        if (items.isEmpty()) return
        val firstGroup = items.first().index
        val still = !listState.isScrollInProgress
        val mode = if (relayout) Mode.Relayout else Mode.Transition
        val edge = (info.viewportSize.height - memory.bottomInset).toFloat()
        for (tile in tiles) {
            val position = tile.group - firstGroup
            when {
                position < 0 -> tile.reveal.set(true, Mode.Jump)
                position > items.lastIndex -> tile.reveal.set(false, Mode.Jump)
                else -> {
                    val top = (items[position].offset - info.viewportStartOffset) + tile.top
                    tile.reveal.set(fitsAbove(top, tile.height, edge, tile.reveal.shown) || (still && tile.reveal.focused), mode)
                }
            }
        }
        for ((group, state) in titles) {
            val position = group - firstGroup
            when {
                position < 0 -> state.reveal.set(true, Mode.Jump)
                position > items.lastIndex -> state.reveal.set(false, Mode.Jump)
                else -> {
                    val top = (items[position].offset - info.viewportStartOffset).toFloat()
                    state.reveal.set(fitsAbove(top, metrics?.band ?: 0f, edge, state.reveal.shown), mode)
                }
            }
        }
        relayout = false
    }

    /** The rule of the right edge, on the vertical axis: enough of [height] is above [edge], with the same hysteresis. */
    private fun fitsAbove(top: Float, height: Float, edge: Float, shown: Boolean): Boolean {
        val threshold = if (shown) TILE_EDGE_HIDE_FRACTION else TILE_EDGE_SHOW_FRACTION
        return edge - top >= minOf(height, edge) * threshold
    }

    private enum class Mode { Transition, Relayout, Jump }

    private fun TileReveal.set(shown: Boolean, mode: Mode) {
        val goal = if (shown) 1f else 0f
        val running = transition?.isActive == true
        if (mode == Mode.Transition || (mode == Mode.Relayout && running)) {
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

/** The grid's [PortraitEdge], kept up to date with the layout and the scroll. Call it only while the effect is on. */
@Composable
internal fun rememberPortraitEdge(listState: LazyListState, memory: PortraitMemory): PortraitEdge {
    val scope = rememberCoroutineScope()
    val edge = remember(listState, scope, memory) { PortraitEdge(listState, scope, memory) }
    // Every scroll step, and when the scroll starts or stops, without recomposition.
    LaunchedEffect(edge) {
        snapshotFlow { Triple(listState.layoutInfo, listState.isScrollInProgress, edge.signal()) }.collect { edge.evaluate() }
    }
    return edge
}

/**
 * Effects of one portrait tile: the bottom-edge state and, in edit mode, the slide to a new place. Both are read only in the
 * layer block of the tile (see [TileFrame]).
 */
internal class PortraitTileEffects(
    reveal: TileReveal?,
    private val slides: PortraitSlides?,
    private val key: String,
) : TileEffects(reveal, null, key) {
    override fun slide(): Offset = slides?.offsetOf(key) ?: Offset.Zero
}
