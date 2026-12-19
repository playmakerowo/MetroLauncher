package com.example.launchermetro.ui.tiles

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** True once the entrance was played, or skipped, in this process. It is never played again until the next one. */
private var entranceDone = false

/** A new entrance for a grid, or null when this process already had its own (recreation, rotation). */
internal fun newGridEntrance(): GridEntrance? = if (entranceDone) null else GridEntrance()

/**
 * Entrance of the home screen: tiles and section titles fade in and slide from the right, section by section and column
 * by column. One clock is shared by the whole grid and read only in the layer blocks, so a frame recomposes nothing.
 * At rest, and after the end, the layers read one flag that does not change.
 */
internal class GridEntrance {
    /** State, read in the layer blocks: the end redraws every tile in place, once. */
    private var active by mutableStateOf(false)
    private val elapsedMs = mutableFloatStateOf(0f)

    /** Place in the sequence, in milliseconds, of every tile by item key and of every title by section id. */
    private var tileDelays: Map<String, Int> = emptyMap()
    private var titleDelays: Map<String, Int> = emptyMap()
    private var groups: List<SectionGroup> = emptyList()
    private var job: Job? = null

    /**
     * Hides the tiles of the first layout. Called in the composition that brings it, so no frame shows them before the
     * entrance. Tiles that come later are not in it and just appear. Always true: the entrance is ready to [run].
     */
    fun prepare(groups: List<SectionGroup>): Boolean {
        this.groups = groups
        setDelays(firstGroup = 0)
        active = true
        return true
    }

    private fun setDelays(firstGroup: Int) {
        val sections = groups.map { it.sectionId }.distinct().withIndex().associate { (index, id) -> id to index }
        val first = groups.getOrNull(firstGroup) ?: return
        val firstColumn = first.columnOffset + first.group.firstColumn
        val firstSection = sections.getValue(first.sectionId)
        val tiles = HashMap<String, Int>()
        val titles = HashMap<String, Int>()
        for (sectionGroup in groups) {
            val section = sections.getValue(sectionGroup.sectionId) - firstSection
            fun delayOf(column: Int): Int =
                ((sectionGroup.columnOffset + column - firstColumn) * ENTRANCE_COLUMN_STEP_MS + section * ENTRANCE_SECTION_STEP_MS)
                    .coerceIn(0, ENTRANCE_MAX_DELAY_MS)
            if (sectionGroup.title != null) titles[sectionGroup.sectionId] = delayOf(sectionGroup.group.firstColumn)
            for (column in sectionGroup.group.columns) {
                for (tile in column.tiles) tiles[tile.item.key] = delayOf(tile.column)
            }
        }
        tileDelays = tiles
        titleDelays = titles
    }

    /** Plays it once the first layout is on screen. Returns at the end, or as soon as [finish] is called. */
    suspend fun run(listState: LazyListState) {
        entranceDone = true
        if (!active) return
        try {
            coroutineScope {
                job = launch {
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }
                    // The saved focus may scroll the row in the first frame: the sequence starts at what is on screen.
                    withFrameNanos { }
                    setDelays(listState.firstVisibleItemIndex)
                    animate(
                        initialValue = 0f,
                        targetValue = ENTRANCE_TOTAL_MS.toFloat(),
                        animationSpec = tween(durationMillis = ENTRANCE_TOTAL_MS, easing = LinearEasing),
                    ) { value, _ -> elapsedMs.floatValue = value }
                }
            }
        } finally {
            active = false
            job = null
        }
    }

    /** Ends it at once, with every tile in place. Called on the first key press. */
    fun finish() {
        if (!active) return
        active = false
        job?.cancel()
    }

    /** 0 while the tile [key] has not started, 1 when it is in place. Read it in a layer block. */
    fun tileAmount(key: String): Float = if (active) amount(tileDelays[key]) else 1f

    /** The same for the title of section [sectionId]. */
    fun titleAmount(sectionId: String): Float = if (active) amount(titleDelays[sectionId]) else 1f

    private fun amount(delay: Int?): Float {
        if (delay == null) return 1f
        return ENTRANCE_EASING.transform(((elapsedMs.floatValue - delay) / ENTRANCE_TILE_MS).coerceIn(0f, 1f))
    }
}
