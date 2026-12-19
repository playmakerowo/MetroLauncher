package com.example.launchermetro.ui.tiles

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.example.launchermetro.R
import com.example.launchermetro.data.ClockEntry
import com.example.launchermetro.data.WeatherInfo
import com.example.launchermetro.ui.theme.AccentBlue
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle

// Every size is a fraction of the tile height (2x1: the cell edge; 2x2: the square edge), so the text
// scales with the grid on any screen. Text does not follow the system font scale (FixedFontScale).
private const val CLOCK_INSET_FRACTION = 0.08f
private const val CLOCK_GAP_FRACTION = 0.05f

// 2x1 (wide) tile.
private const val WIDE_TIME_FRACTION = 0.36f
private const val WIDE_DATE_FRACTION = 0.14f
private const val WIDE_TEMP_FRACTION = 0.22f
private const val WIDE_DETAIL_FRACTION = 0.13f

/** Larger than the temperature, because the icon has its own margins. Icon plus high/low stay as high as time plus date. */
private const val WIDE_ICON_FRACTION = 0.3f

/** In the 2x1 tile the time may take at most this share of the inner width; the weather takes the rest. */
private const val WIDE_TIME_MAX_SHARE = 0.6f

// 2x2 (square) tile: time, date, weather with a large temperature, condition, high/low, then the city.
// The desired sizes are shares of the square edge; they are scaled down together when the lines do not fit.
private const val SQUARE_TIME_FRACTION = 0.22f
private const val SQUARE_DATE_FRACTION = 0.085f
private const val SQUARE_WEATHER_FRACTION = 0.2f
private const val SQUARE_DETAIL_FRACTION = 0.08f

/** Space between two lines of the square tile, as a share of its edge. */
private const val SQUARE_LINE_GAP_FRACTION = 0.03f

/** Icon edge: the weather line plus the gaps above and below it, so it never reaches the next lines. */
private const val SQUARE_ICON_FRACTION = SQUARE_WEATHER_FRACTION + 2f * SQUARE_LINE_GAP_FRACTION

/** The smallest scale the square tile text may take. */
private const val SQUARE_MIN_SCALE = 0.4f

/** In the 2x1 tile the condition may take at most this share of the tile width; the city keeps the rest. */
private const val CLOCK_CONDITION_MAX_SHARE = 0.4f

/** A tile taller than this share of its width is the square (2x2) layout. The 2x1 tile is about 0.45. */
private const val CLOCK_SQUARE_ASPECT = 0.7f

/** Font size used to measure the time width. Width is linear in font size, so the fit is scaled from it. */
private const val CLOCK_FIT_PROBE_SP = 100f

/** Keeps the fitted time a little inside the measured width, so rounding never clips it. */
private const val CLOCK_FIT_SAFETY = 0.97f

private const val MILLIS_PER_MINUTE = 60_000L

/** Small delay after each minute boundary, so the new minute is already current when read. */
private const val CLOCK_TICK_SLACK_MS = 50L

private val ClockChangeFilter: IntentFilter = IntentFilter().apply {
    addAction(Intent.ACTION_TIME_CHANGED)
    addAction(Intent.ACTION_TIMEZONE_CHANGED)
}

/** Clock text as read at one moment. Plain value, replaced once a minute. */
internal class ClockReading(val time: String, val date: String)

/** Reads the clock with the system 12/24 h setting and the short date, both in the pattern of [locale]. */
private fun readClock(context: Context, locale: Locale): ClockReading {
    val now = Date()
    val zone = TimeZone.getDefault()
    val time = timeFormat(locale, DateFormat.is24HourFormat(context)).apply { timeZone = zone }.format(now)
    val date = shortDateFormat(locale).apply { timeZone = zone }.format(now)
    return ClockReading(time, date)
}

/** Milliseconds until the next minute boundary, plus a small slack. */
private fun millisUntilNextMinute(): Long =
    MILLIS_PER_MINUTE - System.currentTimeMillis() % MILLIS_PER_MINUTE + CLOCK_TICK_SLACK_MS

/**
 * Clock-weather tile, in two sizes chosen by its shape. 2x1 (wide): time and date top left, weather top right,
 * city bottom left with the condition beside it. 2x2 (square): time, date, weather with a large temperature,
 * condition and high/low on the right, city in the label band.
 *
 * The time is never ellipsized or clipped: it is sized from its measured width. In the 2x1 tile the date is
 * shown only when it fits above the label band. In the 2x2 tile every line has its own row, and the text is
 * scaled down together when the lines would not fit, so nothing overlaps the label band or each other. A long
 * city name is ellipsized in the label band only. Without [weather], the label says "Elegir ciudad".
 * [AccentBlue] with the slight [tileGradient], white text and [WeatherIcon]. Focus, move and long press
 * work as in [TileFrame].
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun ClockWeatherTile(
    width: Dp,
    height: Dp,
    weather: WeatherInfo?,
    colors: TileColors,
    onClick: () -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: (key: String) -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    val key = ClockEntry.key
    val onFocus: () -> Unit = remember(key, onFocused) { { onFocused(key) } }
    val square = height > width * CLOCK_SQUARE_ASPECT
    TileFrame(
        width = width,
        height = height,
        background = AccentBlue,
        colors = colors,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
        backgroundBrush = remember { tileGradient(AccentBlue) },
    ) {
        FixedFontScale {
            if (square) {
                ClockSquareFace(width = width, height = height, weather = weather)
            } else {
                ClockWideFace(width = width, height = height, weather = weather)
            }
        }
    }
}

/** Reads the clock once a minute, aligned to the minute, and on time or time zone changes. */
@Composable
internal fun rememberClockReading(): ClockReading {
    val context = LocalContext.current
    val locale = currentLocale()
    val visible = LocalTileVisible.current
    // A new locale reads the clock again, so the date and time patterns follow the language at once.
    var reading by remember(context, locale) { mutableStateOf(readClock(context, locale)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // The minute timer and the time-change receiver run only while the tile is on screen and the activity is started.
    // Each start (and becoming visible) reads the clock at once, so no stale minute is shown on return.
    LaunchedEffect(context, visible, locale, lifecycle) {
        if (!visible) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context, intent: Intent) {
                    reading = readClock(receiverContext, locale)
                }
            }
            ContextCompat.registerReceiver(context, receiver, ClockChangeFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
            try {
                reading = readClock(context, locale)
                while (true) {
                    delay(millisUntilNextMinute())
                    reading = readClock(context, locale)
                }
            } finally {
                context.unregisterReceiver(receiver)
            }
        }
    }
    return reading
}

/** Time size: the desired size, reduced until the measured width of [text] fits [maxWidth]. */
@Composable
internal fun rememberFittedTime(text: String, desiredSp: Float, maxWidth: Dp): TextUnit {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    return remember(text, desiredSp, maxWidth, density, measurer) {
        fitTimeSize(measurer, text, desiredSp, maxWidth, density)
    }
}

/**
 * Largest time size, not above [desiredSp], whose measured width of [text] fits [maxWidth]. The density is the
 * tile's fixed-scale density, so sp equals density pixels times the size. Width is linear in size.
 */
private fun fitTimeSize(
    measurer: TextMeasurer,
    text: String,
    desiredSp: Float,
    maxWidth: Dp,
    density: Density,
): TextUnit {
    val probe = measurer.measure(
        text = text,
        style = TextStyle(
            fontFamily = TILE_LABEL_FONT_FAMILY,
            fontWeight = FontWeight.Light,
            fontSize = CLOCK_FIT_PROBE_SP.sp,
            lineHeight = CLOCK_FIT_PROBE_SP.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
        softWrap = false,
        maxLines = 1,
    )
    val probeWidthPx = probe.size.width.toFloat()
    if (probeWidthPx <= 0f) return desiredSp.sp
    val fitSp = CLOCK_FIT_PROBE_SP * maxWidth.value * density.density / probeWidthPx * CLOCK_FIT_SAFETY
    return minOf(desiredSp, fitSp).sp
}

/**
 * The 2x1 date is shown when the top inset, the time and the date fit above the label band. The rule uses the
 * real height, not a fixed threshold, so the date appears as soon as it fits. The line factors (see
 * [rememberLineFactor]) are 1 for Latin text and larger for scripts whose lines are taller.
 */
private fun wideShowsDate(height: Dp, timeFactor: Float, dateFactor: Float): Boolean {
    val h = height.value
    val needed = h * CLOCK_INSET_FRACTION + h * WIDE_TIME_FRACTION * timeFactor + h * WIDE_DATE_FRACTION * dateFactor
    return needed <= h - TILE_LABEL_BAND.value - ICON_LABEL_GAP.value
}

/** 2x1 layout: time and date on the left, weather on the right, city and condition in the label band. */
@Composable
private fun BoxScope.ClockWideFace(width: Dp, height: Dp, weather: WeatherInfo?) {
    val reading = rememberClockReading()
    val chooseCity = stringResource(R.string.city_choose)
    val inset = height * CLOCK_INSET_FRACTION
    val measurer = rememberTextMeasurer()
    val timeFactor = rememberLineFactor(reading.time, measurer)
    val dateFactor = rememberLineFactor(reading.date, measurer)
    val showDate = wideShowsDate(height, timeFactor, dateFactor)
    val innerWidth = width - TILE_LABEL_PADDING_HORIZONTAL - inset
    val timeMaxWidth = if (weather == null) innerWidth else innerWidth * WIDE_TIME_MAX_SHARE
    val timeSize = rememberFittedTime(reading.time, height.value * WIDE_TIME_FRACTION, timeMaxWidth)
    Row(
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .padding(start = TILE_LABEL_PADDING_HORIZONTAL, top = inset, end = inset),
    ) {
        Column {
            ClockText(text = reading.time, size = timeSize, color = Color.White, weight = FontWeight.Light, lineFactor = timeFactor)
            if (showDate) {
                ClockText(
                    text = reading.date,
                    size = (height.value * WIDE_DATE_FRACTION).sp,
                    color = Color.White,
                    lineFactor = dateFactor,
                )
            }
        }
        if (weather != null) {
            WideWeatherColumn(
                weather = weather,
                height = height,
                detailed = showDate,
                modifier = Modifier.weight(1f),
            )
        }
    }
    ClockLabelRow(
        city = weather?.let { cityDisplayName(it.city) } ?: chooseCity,
        condition = if (weather != null && showDate) conditionLabel(weather.condition) else null,
        inset = inset,
        conditionMaxWidth = width * CLOCK_CONDITION_MAX_SHARE,
    )
}

/** 2x1 weather: icon and temperature on one row, then high/low when [detailed]. End-aligned. */
@Composable
private fun WideWeatherColumn(weather: WeatherInfo, height: Dp, detailed: Boolean, modifier: Modifier) {
    val gap = height * CLOCK_GAP_FRACTION
    val tempSize = (height.value * WIDE_TEMP_FRACTION).sp
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherIcon(
                condition = weather.condition,
                contentDescription = null,
                modifier = Modifier.size(height * WIDE_ICON_FRACTION),
            )
            Spacer(modifier = Modifier.width(gap))
            ClockText(text = "${weather.temperatureC}°", size = tempSize, color = Color.White, weight = FontWeight.Light)
        }
        if (detailed) {
            ClockText(
                text = "${weather.highC}°/${weather.lowC}°",
                size = (height.value * WIDE_DETAIL_FRACTION).sp,
                color = Color.White,
                align = TextAlign.End,
            )
        }
    }
}

/**
 * 2x2 layout: time and date on the left, then the weather block on the right, all stacked top to bottom with
 * one row per line and an explicit gap between rows. The line sizes are the shares above, scaled together by
 * the height left above the label band, so the stack always fits and never reaches the city line. The time is
 * also fitted to the width. The city sits in the label band.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun BoxScope.ClockSquareFace(width: Dp, height: Dp, weather: WeatherInfo?) {
    val reading = rememberClockReading()
    val chooseCity = stringResource(R.string.city_choose)
    val edge = height.value
    val inset = edge * CLOCK_INSET_FRACTION
    val gap = edge * SQUARE_LINE_GAP_FRACTION
    // Lines: time, date; and with weather also the weather row, condition and high/low. One gap between lines.
    val gapCount = if (weather == null) 1 else 4
    // Each line box is its size times a factor: 1 for Latin, more for scripts with taller lines (Thai, Chinese,
    // Japanese, Hindi). The factors go into the budget, so the stack shrinks to fit instead of overlapping.
    val measurer = rememberTextMeasurer()
    val timeFactor = rememberLineFactor(reading.time, measurer)
    val dateFactor = rememberLineFactor(reading.date, measurer)
    val conditionText = weather?.let { conditionLabel(it.condition) }.orEmpty()
    val conditionFactor = rememberLineFactor(conditionText, measurer)
    val detailText = weather?.let { "${it.highC}°/${it.lowC}°" }.orEmpty()
    val detailFactor = rememberLineFactor(detailText, measurer)
    val lineShares = SQUARE_TIME_FRACTION * timeFactor + SQUARE_DATE_FRACTION * dateFactor +
        if (weather == null) {
            0f
        } else {
            SQUARE_WEATHER_FRACTION + SQUARE_DETAIL_FRACTION * (conditionFactor + detailFactor)
        }
    val textBudget = edge - inset - (TILE_LABEL_BAND + ICON_LABEL_GAP).value - gap * gapCount
    val scale = (textBudget / (edge * lineShares)).coerceIn(SQUARE_MIN_SCALE, 1f)
    val innerWidth = width - TILE_LABEL_PADDING_HORIZONTAL - inset.dp
    val timeSize = rememberFittedTime(reading.time, edge * SQUARE_TIME_FRACTION * scale, innerWidth)
    val dateSize = (edge * SQUARE_DATE_FRACTION * scale).sp
    val weatherSize = (edge * SQUARE_WEATHER_FRACTION * scale).sp
    val detailSize = (edge * SQUARE_DETAIL_FRACTION * scale).sp
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = TILE_LABEL_PADDING_HORIZONTAL,
                top = inset.dp,
                end = inset.dp,
                bottom = TILE_LABEL_BAND + ICON_LABEL_GAP,
            ),
    ) {
        ClockText(text = reading.time, size = timeSize, color = Color.White, weight = FontWeight.Light, lineFactor = timeFactor)
        Spacer(modifier = Modifier.height(gap.dp))
        ClockText(text = reading.date, size = dateSize, color = Color.White, lineFactor = dateFactor)
        if (weather != null) {
            Spacer(modifier = Modifier.height(gap.dp))
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // The row keeps the height of the temperature; the larger icon reaches into the line gaps.
                    val iconSize = (edge * SQUARE_ICON_FRACTION * scale).dp
                    Box(
                        modifier = Modifier.size(width = iconSize, height = (edge * SQUARE_WEATHER_FRACTION * scale).dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        WeatherIcon(
                            condition = weather.condition,
                            contentDescription = null,
                            modifier = Modifier.requiredSize(iconSize),
                        )
                    }
                    Spacer(modifier = Modifier.width(gap.dp))
                    ClockText(
                        text = "${weather.temperatureC}°",
                        size = weatherSize,
                        color = Color.White,
                        weight = FontWeight.Light,
                    )
                }
                Spacer(modifier = Modifier.height(gap.dp))
                ClockText(
                    text = conditionText,
                    size = detailSize,
                    color = Color.White,
                    align = TextAlign.End,
                    lineFactor = conditionFactor,
                )
                Spacer(modifier = Modifier.height(gap.dp))
                ClockText(
                    text = detailText,
                    size = detailSize,
                    color = Color.White,
                    align = TextAlign.End,
                    lineFactor = detailFactor,
                )
            }
        }
    }
    ClockLabelRow(city = weather?.let { cityDisplayName(it.city) } ?: chooseCity, condition = null, inset = inset.dp)
}

/**
 * Bottom label band of the clock tile: the city on the left, then the condition if given, ellipsized at
 * [conditionMaxWidth] so a long translation never pushes the city out. Same left inset as the top content.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun BoxScope.ClockLabelRow(
    city: String,
    condition: String?,
    inset: Dp,
    conditionMaxWidth: Dp = Dp.Unspecified,
) {
    Row(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(start = TILE_LABEL_PADDING_HORIZONTAL, end = inset, bottom = TILE_LABEL_PADDING_VERTICAL),
    ) {
        Text(
            text = city,
            color = Color.White,
            style = TILE_LABEL_STYLE,
            textAlign = TextAlign.Start,
            maxLines = TILE_LABEL_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (condition != null) {
            Text(
                text = condition,
                color = Color.White,
                style = TILE_LABEL_STYLE,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = TILE_LABEL_PADDING_HORIZONTAL)
                    .widthIn(max = conditionMaxWidth),
            )
        }
    }
}

/** The first and last line of a taller box are not trimmed and the text sits in the middle, so marks keep their room. */
private val CenteredLineStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Font size used to measure the natural line height of a text. */
private const val LINE_PROBE_SP = 100f

/**
 * Natural line height, as a multiple of the font size, that a Latin line has in the default font (about 1.17) with a
 * little margin. A line taller than this belongs to a script with a taller fallback font.
 */
private const val LATIN_NATURAL_LINE_RATIO = 1.2f

/**
 * How much taller than the font size the line box of [text] must be so it does not touch the lines around it: 1 for
 * Latin text, so its look does not change, and more for scripts whose fallback font has a taller line. Measured with
 * the real text and fallback fonts, once per text.
 */
@Composable
internal fun rememberLineFactor(text: String, measurer: TextMeasurer): Float =
    remember(text, measurer) { lineFactorOf(measurer, text) }

internal fun lineFactorOf(measurer: TextMeasurer, text: String): Float {
    if (text.isEmpty()) return 1f
    val probe = measurer.measure(
        text = text,
        style = TextStyle(
            fontFamily = TILE_LABEL_FONT_FAMILY,
            fontSize = LINE_PROBE_SP.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
        softWrap = false,
        maxLines = 1,
        density = Density(1f, 1f),
    )
    return maxOf(1f, probe.size.height / (LINE_PROBE_SP * LATIN_NATURAL_LINE_RATIO))
}

/**
 * One line of clock text. Line height equals the font size times [lineFactor] (1 unless the script needs more, see
 * [rememberLineFactor]), with the platform font padding off. Never wraps and never ellipsized: the sizes are chosen
 * so the text fits.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun ClockText(
    text: String,
    size: TextUnit,
    color: Color,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Start,
    lineFactor: Float = 1f,
) {
    Text(
        text = text,
        color = color,
        style = TextStyle(
            fontFamily = TILE_LABEL_FONT_FAMILY,
            fontWeight = weight,
            fontSize = size,
            lineHeight = size * lineFactor,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            // Only for a taller box: Latin lines keep the default, so they look as before.
            lineHeightStyle = if (lineFactor > 1f) CenteredLineStyle else null,
        ),
        textAlign = align,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
    )
}

