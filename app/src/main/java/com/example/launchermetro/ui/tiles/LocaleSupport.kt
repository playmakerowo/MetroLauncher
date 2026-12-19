package com.example.launchermetro.ui.tiles

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Epoch day 3 (1970-01-04) was a Sunday. Weekday names are read from the seven days from there. */
private const val FIRST_SUNDAY_EPOCH_DAY = 3L
private const val DAYS_PER_WEEK_COUNT = 7
private const val MILLIS_PER_DAY = 86_400_000L

/** Pattern skeletons for [DateFormat.getBestDateTimePattern]. */
private const val SKELETON_DATE_SHORT = "EEEdMMM"
private const val SKELETON_MONTH_YEAR = "LLLLyyyy"
private const val SKELETON_TIME_24 = "Hm"
private const val SKELETON_TIME_12 = "hm"
private const val PATTERN_WEEKDAY_NARROW = "EEEEE"
private const val PATTERN_WEEKDAY_SHORT = "EEE"

/**
 * The locale of the current configuration (the launcher's own language, see the language setting), read from
 * composition so every user of it is composed again when the configuration changes.
 */
@Composable
internal fun currentLocale(): Locale {
    val configuration = LocalConfiguration.current
    return remember(configuration) {
        val locales = configuration.locales
        if (locales.isEmpty) Locale.getDefault() else locales[0]
    }
}

/** Short date ("lun 5 dic") in the pattern that [locale] uses for those fields. */
internal fun shortDateFormat(locale: Locale): SimpleDateFormat =
    SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, SKELETON_DATE_SHORT), locale)

/** Time in the system 12 or 24 hour setting, in the pattern of [locale]. */
internal fun timeFormat(locale: Locale, is24Hour: Boolean): SimpleDateFormat = SimpleDateFormat(
    DateFormat.getBestDateTimePattern(locale, if (is24Hour) SKELETON_TIME_24 else SKELETON_TIME_12),
    locale,
)

/** Month and year ("Diciembre 2026"), first letter in upper case when the language has case. */
internal fun monthYearLabel(locale: Locale, time: Long): String =
    SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, SKELETON_MONTH_YEAR), locale)
        .format(time)
        .replaceFirstChar { it.titlecase(locale) }

/**
 * First day of the week as [Calendar.getFirstDayOfWeek] (1 = Sunday, 2 = Monday), from the locale including its
 * region. A language with no region (for example "es") takes the region of the system's own locale, so a TV set to
 * Chile starts the week on Monday even when the launcher's language is plain Spanish.
 */
internal fun firstDayOfWeek(locale: Locale): Int {
    val effective = if (locale.country.isEmpty()) {
        val systemLocales = Resources.getSystem().configuration.locales
        val systemRegion = if (systemLocales.isEmpty) "" else systemLocales[0].country
        if (systemRegion.isEmpty()) locale else Locale.Builder().setLocale(locale).setRegion(systemRegion).build()
    } else {
        locale
    }
    return Calendar.getInstance(effective).firstDayOfWeek
}

/** Narrow weekday names ("L", "M"…) of [locale], Sunday first: index = [Calendar.DAY_OF_WEEK] - 1. */
internal fun narrowWeekdayNames(locale: Locale): List<String> =
    weekdayNames(locale, PATTERN_WEEKDAY_NARROW, FIRST_SUNDAY_EPOCH_DAY)

/** Short weekday names ("lun"…) of [locale] indexed by epoch day modulo 7: index 0 is Thursday (epoch day 0). */
internal fun shortWeekdayNamesByEpochDay(locale: Locale): List<String> =
    weekdayNames(locale, PATTERN_WEEKDAY_SHORT, 0L)

private fun weekdayNames(locale: Locale, pattern: String, firstEpochDay: Long): List<String> {
    val format = SimpleDateFormat(pattern, locale).apply { timeZone = TimeZone.getTimeZone("UTC") }
    return List(DAYS_PER_WEEK_COUNT) { format.format((firstEpochDay + it) * MILLIS_PER_DAY) }
}
