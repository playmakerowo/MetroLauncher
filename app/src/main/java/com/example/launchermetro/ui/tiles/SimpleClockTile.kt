package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.launchermetro.R
import com.example.launchermetro.data.SimpleClockEntry

/**
 * Simple clock block (2x1): large time and the date, no weather. It reads the same once-a-minute clock as the
 * clock-weather tile (see [rememberClockReading]): no per-second work, and the timer runs only while the tile is
 * on screen. The time is fitted to the width. Both lines scale down together when they would reach the label band.
 */
@Composable
internal fun SimpleClockTile(
    width: Dp,
    height: Dp,
    colors: TileColors,
    onClick: () -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: (key: String) -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    val key = SimpleClockEntry.key
    val onFocus: () -> Unit = remember(key, onFocused) { { onFocused(key) } }
    val ink = remember { gradientLabelColor(SIMPLE_CLOCK_BACKGROUND) }
    TileFrame(
        width = width,
        height = height,
        background = SIMPLE_CLOCK_BACKGROUND,
        colors = colors,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
        backgroundBrush = remember { tileGradient(SIMPLE_CLOCK_BACKGROUND) },
    ) {
        FixedFontScale {
            val reading = rememberClockReading()
            val label = stringResource(R.string.simple_clock_label)
            val edge = height.value
            val inset = height * BLOCK_INSET_FRACTION
            val gap = edge * SIMPLE_CLOCK_GAP_FRACTION
            val budget = edge - inset.value - (TILE_LABEL_BAND + ICON_LABEL_GAP).value - gap
            // Line boxes are taller than the font for some scripts (see rememberLineFactor); the budget includes it.
            val measurer = rememberTextMeasurer()
            val timeFactor = rememberLineFactor(reading.time, measurer)
            val dateFactor = rememberLineFactor(reading.date, measurer)
            val scale = (budget / (edge * (SIMPLE_CLOCK_TIME_FRACTION * timeFactor + SIMPLE_CLOCK_DATE_FRACTION * dateFactor)))
                .coerceIn(SIMPLE_CLOCK_MIN_SCALE, 1f)
            val innerWidth = width - TILE_LABEL_PADDING_HORIZONTAL - inset
            val timeSize = rememberFittedTime(reading.time, edge * SIMPLE_CLOCK_TIME_FRACTION * scale, innerWidth)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = TILE_LABEL_PADDING_HORIZONTAL, top = inset, end = inset),
            ) {
                ClockText(text = reading.time, size = timeSize, color = ink, weight = FontWeight.Light, lineFactor = timeFactor)
                Spacer(modifier = Modifier.height(gap.dp))
                ClockText(
                    text = reading.date,
                    size = (edge * SIMPLE_CLOCK_DATE_FRACTION * scale).sp,
                    color = ink,
                    lineFactor = dateFactor,
                )
            }
            TileLabel(text = label, color = ink)
        }
    }
}
