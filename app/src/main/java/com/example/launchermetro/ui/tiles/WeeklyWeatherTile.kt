package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.example.launchermetro.R
import com.example.launchermetro.data.DailyForecast
import com.example.launchermetro.data.WeeklyWeatherEntry

/**
 * Weekly weather tile, one row high and 2 or 3 cells wide. Shows the next days in equal columns: short
 * weekday, [WeatherIcon], high and low. The number of days is as many as fit with comfortable columns (at
 * most [WEEK_MAX_DAYS]). The text size comes from the tile height and from the column width, so columns stay
 * airy, and the icon is [WEEK_ICON_RATIO] times as large. Without a forecast it says "Clima semanal" and
 * "Elegir ciudad". [WEEKLY_WEATHER_BACKGROUND] with the slight [tileGradient], white text, font scale 1. Focus,
 * move and long press work as in [TileFrame].
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun WeeklyWeatherTile(
    width: Dp,
    height: Dp,
    forecast: List<DailyForecast>,
    colors: TileColors,
    onClick: () -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: (key: String) -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    val key = WeeklyWeatherEntry.key
    val onFocus: () -> Unit = remember(key, onFocused) { { onFocused(key) } }
    // Resolved once per composition and locale, not per day column or per frame.
    val title = stringResource(R.string.block_weekly_weather)
    val chooseCity = stringResource(R.string.city_choose)
    val locale = currentLocale()
    val weekdays = remember(locale) { shortWeekdayNamesByEpochDay(locale) }
    val measurer = rememberTextMeasurer()
    // Tallest weekday name of the language (see rememberLineFactor): its slot is taller, and the text size shrinks.
    val weekdayFactor = remember(weekdays, measurer) { weekdays.maxOf { lineFactorOf(measurer, it) } }
    TileFrame(
        width = width,
        height = height,
        background = WEEKLY_WEATHER_BACKGROUND,
        colors = colors,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
        backgroundBrush = remember { tileGradient(WEEKLY_WEATHER_BACKGROUND) },
    ) {
        FixedFontScale {
            val inset = height * WEEK_INSET_FRACTION
            if (forecast.isEmpty()) {
                // The title stays above the label band, so it never touches "Elegir ciudad".
                val compact = height < WEEK_COMPACT_MAX_HEIGHT
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = inset, top = inset, end = inset, bottom = TILE_LABEL_BAND + ICON_LABEL_GAP),
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = if (compact) WEEK_TEXT_SIZE_COMPACT else WEEK_TEMP_TEXT_SIZE,
                        lineHeight = if (compact) WEEK_LINE_HEIGHT_COMPACT else WEEK_TEMP_LINE_HEIGHT,
                        fontFamily = TILE_LABEL_FONT_FAMILY,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TileLabel(text = chooseCity, color = Color.White)
            } else {
                val innerWidth = width - inset * 2
                val days = dayCountFor(innerWidth, height, forecast.size)
                val unit = weekTextSize(height, innerWidth / days.toFloat(), weekdayFactor)
                val gap = height * WEEK_GAP_FRACTION
                Row(modifier = Modifier.fillMaxSize().padding(inset)) {
                    for (index in 0 until days) {
                        DayColumn(
                            day = forecast[index],
                            unit = unit,
                            gap = gap,
                            weekdays = weekdays,
                            weekdayFactor = weekdayFactor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * How many day columns to show: as many as keep each column at least [WEEK_COLUMN_MIN_FRACTION] of the tile
 * height wide, at most [WEEK_MAX_DAYS] and never more than the forecast has. At least one.
 */
private fun dayCountFor(innerWidth: Dp, height: Dp, available: Int): Int {
    val minColumn = height.value * WEEK_COLUMN_MIN_FRACTION
    val fit = (innerWidth.value / minColumn).toInt()
    return minOf(fit, available, WEEK_MAX_DAYS).coerceAtLeast(1)
}

/**
 * Text size in sp: the height share, reduced when a column is too narrow for its text. Four stacked lines
 * (weekday, icon, high, low) must fit the height, so the height share is the normal limit.
 */
private fun weekTextSize(height: Dp, columnWidth: Dp, weekdayFactor: Float): Float {
    // The stack is the weekday slot (taller for some scripts), the icon, two lines of numbers and three gaps.
    val room = height.value * (1f - 2f * WEEK_INSET_FRACTION - 3f * WEEK_GAP_FRACTION)
    val byHeight = room / (weekdayFactor + WEEK_ICON_RATIO + 2f)
    return minOf(height.value * WEEK_TEXT_FRACTION, columnWidth.value / WEEK_TEXT_PER_WIDTH, byHeight)
}

/** Text style for the day columns. No line height: [DayText] sets the height each line takes. */
private fun dayTextStyle(size: TextUnit): TextStyle = TextStyle(
    fontFamily = TILE_LABEL_FONT_FAMILY,
    fontSize = size,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/**
 * One line of a day column, in a slot exactly [slot] high. The font's own line box is taller (about 1.17 times the
 * text size) and runs over the slot evenly above and below, without being clipped.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DayText(text: String, style: TextStyle, slot: Dp) {
    Text(
        text = text,
        color = Color.White,
        style = style,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .height(slot)
            .wrapContentHeight(align = Alignment.CenterVertically, unbounded = true),
    )
}

/**
 * One day: weekday, icon, high, low, with [gap] between the lines. Each text line takes [unit] dp, so the height of
 * the stack does not depend on the font. The stack is centered in the height of the tile.
 */
@Composable
private fun DayColumn(
    day: DailyForecast,
    unit: Float,
    gap: Dp,
    weekdays: List<String>,
    weekdayFactor: Float,
    modifier: Modifier,
) {
    val style = remember(unit) { dayTextStyle(unit.sp) }
    Column(
        modifier = modifier.fillMaxHeight(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DayText(text = weekdayLabel(day.epochDay, weekdays), style = style, slot = (unit * weekdayFactor).dp)
        Spacer(modifier = Modifier.height(gap))
        WeatherIcon(
            condition = day.condition,
            contentDescription = conditionLabel(day.condition),
            modifier = Modifier.size(unit.dp * WEEK_ICON_RATIO),
        )
        Spacer(modifier = Modifier.height(gap))
        DayText(text = "${day.highC}°", style = style, slot = unit.dp)
        Spacer(modifier = Modifier.height(gap))
        DayText(text = "${day.lowC}°", style = style, slot = unit.dp)
    }
}

/** Short weekday of an epoch day from the locale's names ([weekdays] is Thursday first). No java.time (minSdk 24). */
private fun weekdayLabel(epochDay: Long, weekdays: List<String>): String =
    weekdays[(epochDay % DAYS_PER_WEEK + DAYS_PER_WEEK).toInt() % DAYS_PER_WEEK.toInt()]
