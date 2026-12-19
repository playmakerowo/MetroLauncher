package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.example.launchermetro.R
import com.example.launchermetro.data.SystemEntry
import com.example.launchermetro.data.SystemStats
import kotlinx.coroutines.flow.Flow

/**
 * The storage name has a short form ([R.string.system_storage_short]) for the tiers that put it next to the GB
 * text: the long name (about 75 dp at 10 sp in Spanish, and longer in German or Russian) and "115.6 / 119.5 GB"
 * (about 75 dp) do not fit together in a 141 dp tile. The name is also ellipsized, so it never pushes the value out.
 */
private const val SYSTEM_NO_VALUE = "—"

/** Text and bar sizes of one tier. Only the full tier has a detail line below the bar. */
private class SystemMetrics(val textSize: TextUnit, val lineHeight: TextUnit, val barHeight: Dp, val gap: Dp)

private val FullMetrics = SystemMetrics(
    textSize = SYSTEM_TITLE_TEXT_SIZE,
    lineHeight = SYSTEM_TITLE_LINE_HEIGHT,
    barHeight = SYSTEM_BAR_HEIGHT,
    gap = SYSTEM_BLOCK_GAP,
)
private val CompactMetrics = SystemMetrics(
    textSize = SYSTEM_COMPACT_TEXT_SIZE,
    lineHeight = SYSTEM_COMPACT_LINE_HEIGHT,
    barHeight = SYSTEM_COMPACT_BAR_HEIGHT,
    gap = SYSTEM_COMPACT_GAP,
)
private val TinyMetrics = SystemMetrics(
    textSize = SYSTEM_TINY_TEXT_SIZE,
    lineHeight = SYSTEM_TINY_LINE_HEIGHT,
    barHeight = SYSTEM_TINY_BAR_HEIGHT,
    gap = SYSTEM_TINY_GAP,
)

/**
 * Long system tile (2 cells): memory and storage bars, each with used / total GB at every size, plus swap when it
 * exists and a third block fits. The blocks are spread evenly through the tile. The layout follows the tile height,
 * so nothing clips: full (percentage on the title line, GB below the bar) when it fits, otherwise a compact or tiny
 * layout with the GB on the title line, no percentage. With swap, the smallest tier that fits three blocks is used,
 * so all three are identical. Bar fills are flat, blue up to [SYSTEM_BAR_BLUE_END_FRACTION] and then mixed towards
 * red from [SYSTEM_BAR_RED_END_FRACTION]. [stats] is collected only while this tile is composed and the lifecycle is
 * at least STARTED, so nothing polls in the background. Only this tile recomposes on a new reading.
 * Translucent [SYSTEM_TILE_BACKGROUND] with the slight [tileGradient], font scale 1.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun SystemTile(
    width: Dp,
    height: Dp,
    stats: Flow<SystemStats>,
    colors: TileColors,
    onClick: () -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: (key: String) -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    val key = SystemEntry.key
    val onFocus: () -> Unit = remember(key, onFocused) { { onFocused(key) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val visible = LocalTileVisible.current
    // Starts with the last values, so a tile composed again (moved to another group, or fading out) is never blank.
    var reading by remember { mutableStateOf(lastReading) }
    // Collects only while on screen: a tile composed ahead of the screen does not poll.
    LaunchedEffect(stats, lifecycle, visible) {
        if (visible) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                stats.collect {
                    lastReading = it
                    reading = it
                }
            }
        }
    }
    val current = reading
    val swapAvailable = (current?.swapTotalBytes ?: 0L) > 0L
    // With swap, pick the smallest tier that fits three identical blocks; otherwise the usual height tier.
    val metrics = when {
        swapAvailable && height >= SYSTEM_FULL_THREE_MIN_HEIGHT -> FullMetrics
        swapAvailable && height >= SYSTEM_COMPACT_THREE_MIN_HEIGHT -> CompactMetrics
        swapAvailable && height >= SYSTEM_TINY_THREE_MIN_HEIGHT -> TinyMetrics
        height >= SYSTEM_FULL_MIN_HEIGHT -> FullMetrics
        height >= SYSTEM_COMPACT_MIN_HEIGHT -> CompactMetrics
        else -> TinyMetrics
    }
    val showSwap = swapAvailable && height >= SYSTEM_TINY_THREE_MIN_HEIGHT
    val full = metrics === FullMetrics
    // Resolved once per composition, not per block or per frame.
    val memoryTitle = stringResource(R.string.system_memory)
    val storageTitle = stringResource(if (full) R.string.system_storage else R.string.system_storage_short)
    val swapTitle = stringResource(R.string.system_swap)
    TileFrame(
        width = width,
        height = height,
        background = SYSTEM_TILE_BACKGROUND,
        colors = colors,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
        backgroundBrush = remember { tileGradient(SYSTEM_TILE_BACKGROUND) },
    ) {
        FixedFontScale {
            val inset = height * ACCESSORY_INSET_FRACTION
            Column(
                modifier = Modifier.fillMaxSize().padding(inset),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                UsageBlock(
                    title = memoryTitle,
                    used = current?.memoryUsedBytes,
                    total = current?.memoryTotalBytes,
                    full = full,
                    metrics = metrics,
                )
                UsageBlock(
                    title = storageTitle,
                    used = current?.storageUsedBytes,
                    total = current?.storageTotalBytes,
                    full = full,
                    metrics = metrics,
                )
                if (showSwap) {
                    UsageBlock(
                        title = swapTitle,
                        used = current?.swapUsedBytes,
                        total = current?.swapTotalBytes,
                        full = full,
                        metrics = metrics,
                    )
                }
            }
        }
    }
}

/**
 * One bar with its title line. In the full tier the title line has the percentage, and used / total GB goes
 * below the bar; in the others the title line has the GB. Null values show a dash. The value is measured
 * first and the name takes the rest, ellipsized, so a narrow tile never cuts the value.
 */
@Composable
private fun UsageBlock(title: String, used: Long?, total: Long?, full: Boolean, metrics: SystemMetrics) {
    val known = used != null && total != null && total > 0L
    val fraction = if (used != null && total != null && total > 0L) {
        (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val gigabytesText = if (used != null && total != null) {
        "${gigabytes(used)} / ${gigabytes(total)} GB"
    } else {
        SYSTEM_NO_VALUE
    }
    val titleValue = when {
        !full -> gigabytesText
        known -> "${(fraction * PERCENT_SCALE).toInt()}%"
        else -> SYSTEM_NO_VALUE
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(metrics.gap),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = title,
                color = Color.White,
                fontSize = metrics.textSize,
                lineHeight = metrics.lineHeight,
                fontFamily = TILE_LABEL_FONT_FAMILY,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = SYSTEM_NAME_VALUE_GAP),
            )
            Text(
                text = titleValue,
                color = Color.White,
                fontSize = metrics.textSize,
                lineHeight = metrics.lineHeight,
                fontFamily = TILE_LABEL_FONT_FAMILY,
                maxLines = 1,
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(metrics.barHeight).background(SYSTEM_BAR_TRACK)) {
            Box(modifier = Modifier.fillMaxWidth(fraction).fillMaxHeight().background(systemBarColor(fraction)))
        }
        if (full) {
            Text(
                text = gigabytesText,
                color = SYSTEM_DETAIL_COLOR,
                fontSize = metrics.textSize,
                lineHeight = metrics.lineHeight,
                fontFamily = TILE_LABEL_FONT_FAMILY,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Flat fill color of one bar: blue until half full, then a mix to red, red from nine tenths. */
private fun systemBarColor(fraction: Float): Color = when {
    fraction <= SYSTEM_BAR_BLUE_END_FRACTION -> SYSTEM_BAR_BLUE
    fraction >= SYSTEM_BAR_RED_END_FRACTION -> SYSTEM_BAR_RED
    else -> lerp(
        SYSTEM_BAR_BLUE,
        SYSTEM_BAR_RED,
        (fraction - SYSTEM_BAR_BLUE_END_FRACTION) / (SYSTEM_BAR_RED_END_FRACTION - SYSTEM_BAR_BLUE_END_FRACTION),
    )
}

/** Bytes as "x.y" GB, rounded down to one decimal, without locale formatting. */
private fun gigabytes(bytes: Long): String {
    val tenths = bytes * GB_TENTHS / BYTES_PER_GB
    return "${tenths / GB_TENTHS}.${tenths % GB_TENTHS}"
}

/** Last values shown by the tile. Main thread only. */
private var lastReading: SystemStats? = null
