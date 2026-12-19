package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.example.launchermetro.data.CalendarEntry
import java.util.Calendar
import java.util.Locale

private const val CALENDAR_DAYS_PER_WEEK = 7

/**
 * One month, ready to draw. [offset] is the number of empty cells before day 1 (from the locale's first weekday),
 * [today] the day of the month, [initials] the weekday letters starting at the locale's first weekday.
 */
private class MonthModel(
    val label: String,
    val offset: Int,
    val days: Int,
    val today: Int,
    val initials: List<String>,
)

/** Month of the current date in [locale]: names, month label and first weekday (with its region, see [firstDayOfWeek]). */
private fun currentMonth(locale: Locale): MonthModel {
    val calendar = Calendar.getInstance(locale)
    val today = calendar.get(Calendar.DAY_OF_MONTH)
    val first = firstDayOfWeek(locale)
    val label = monthYearLabel(locale, calendar.timeInMillis)
    val names = narrowWeekdayNames(locale)
    calendar.set(Calendar.DAY_OF_MONTH, 1)
    val offset = (calendar.get(Calendar.DAY_OF_WEEK) - first + CALENDAR_DAYS_PER_WEEK) % CALENDAR_DAYS_PER_WEEK
    val initials = List(CALENDAR_DAYS_PER_WEEK) { index ->
        names[(first - 1 + index) % CALENDAR_DAYS_PER_WEEK]
    }
    return MonthModel(label, offset, calendar.getActualMaximum(Calendar.DAY_OF_MONTH), today, initials)
}

/**
 * Month calendar block (2x2): weekday initials and the day grid, today marked by a filled square, the month and
 * year in the label corner. No permissions, no data from outside. The month is rebuilt only when the date text
 * of the clock reading or the locale changes (once a day, see [rememberClockReading]). Six week rows are always reserved, so
 * a month that spans six weeks fits, and the whole grid is one draw with its text measured when the size changes.
 */
@Composable
internal fun CalendarTile(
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
    val key = CalendarEntry.key
    val onFocus: () -> Unit = remember(key, onFocused) { { onFocused(key) } }
    val ink = remember { gradientLabelColor(CALENDAR_TILE_BACKGROUND) }
    TileFrame(
        width = width,
        height = height,
        background = CALENDAR_TILE_BACKGROUND,
        colors = colors,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
        backgroundBrush = remember { tileGradient(CALENDAR_TILE_BACKGROUND) },
    ) {
        FixedFontScale {
            val date = rememberClockReading().date
            val locale = currentLocale()
            val month = remember(date, locale) { currentMonth(locale) }
            val measurer = rememberTextMeasurer()
            val inset = height * BLOCK_INSET_FRACTION
            val grid = remember(month, measurer, ink) { Modifier.monthGrid(month, measurer, ink, CALENDAR_TILE_BACKGROUND) }
            TileLabel(text = month.label, color = ink)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = inset,
                        top = inset,
                        end = inset,
                        bottom = TILE_LABEL_BAND + ICON_LABEL_GAP,
                    )
                    .then(grid),
            )
        }
    }
}

/** Draws the weekday row and the days in [CALENDAR_LINES] equal lines. Text is measured once per size. */
private fun Modifier.monthGrid(month: MonthModel, measurer: TextMeasurer, ink: Color, background: Color): Modifier =
    drawWithCache {
        val columnWidth = size.width / CALENDAR_DAYS_PER_WEEK
        val lineHeight = size.height / CALENDAR_LINES
        val textPx = minOf(columnWidth, lineHeight) * CALENDAR_TEXT_FRACTION
        // Sizes are in pixels, so the system font scale never changes the grid (same rule as FixedFontScale).
        val fixed = Density(density, fontScale = 1f)
        fun measure(text: String, color: Color, weight: FontWeight): TextLayoutResult = measurer.measure(
            text = text,
            style = TextStyle(
                color = color,
                fontFamily = TILE_LABEL_FONT_FAMILY,
                fontWeight = weight,
                fontSize = (textPx / density).sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            softWrap = false,
            maxLines = 1,
            // A long weekday name (German, Thai) is cut with an ellipsis inside its own column, never over the next.
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = columnWidth.toInt()),
            density = fixed,
        )
        val headerColor = ink.copy(alpha = CALENDAR_HEADER_ALPHA)
        val headers = month.initials.map { measure(it, headerColor, FontWeight.Normal) }
        val days = List(month.days) { index ->
            val day = index + 1
            if (day == month.today) {
                measure(day.toString(), background.copy(alpha = CALENDAR_TODAY_TEXT_ALPHA), FontWeight.Normal)
            } else {
                measure(day.toString(), ink, FontWeight.Light)
            }
        }
        val todayInset = minOf(columnWidth, lineHeight) * CALENDAR_TODAY_INSET_FRACTION
        onDrawBehind {
            fun center(text: TextLayoutResult, column: Int, line: Int): Offset = Offset(
                column * columnWidth + (columnWidth - text.size.width) / 2f,
                line * lineHeight + (lineHeight - text.size.height) / 2f,
            )
            headers.forEachIndexed { column, text -> drawText(text, topLeft = center(text, column, 0)) }
            days.forEachIndexed { index, text ->
                val cell = month.offset + index
                val column = cell % CALENDAR_DAYS_PER_WEEK
                val line = cell / CALENDAR_DAYS_PER_WEEK + 1
                if (index + 1 == month.today) {
                    drawRect(
                        color = ink,
                        topLeft = Offset(column * columnWidth + todayInset, line * lineHeight + todayInset),
                        size = Size(columnWidth - 2f * todayInset, lineHeight - 2f * todayInset),
                    )
                }
                drawText(text, topLeft = center(text, column, line))
            }
        }
    }
