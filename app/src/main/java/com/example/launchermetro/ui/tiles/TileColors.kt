package com.example.launchermetro.ui.tiles

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.launchermetro.data.AppEntry
import com.example.launchermetro.data.AppItem
import com.example.launchermetro.data.CalendarEntry
import com.example.launchermetro.data.ClockEntry
import com.example.launchermetro.data.FolderEntry
import com.example.launchermetro.data.LauncherItem
import com.example.launchermetro.data.MoreAppsEntry
import com.example.launchermetro.data.NetworkEntry
import com.example.launchermetro.data.RecentAppsEntry
import com.example.launchermetro.data.SimpleClockEntry
import com.example.launchermetro.data.SystemEntry
import com.example.launchermetro.data.WallpapersEntry
import com.example.launchermetro.data.WeeklyWeatherEntry
import com.example.launchermetro.ui.theme.AccentBlue

/**
 * Colors for tile focus. Background and label color are derived per tile: see [assignTileBackgrounds]
 * and [tileLabelColor]. Values come from theme tokens or named constants, never inline hex (AGENTS.md §4).
 */
data class TileColors(
    val focusBorder: Color,
)

/**
 * Placeholder defaults until theme-style confirms the tile tokens (AGENTS.md §7 Q5).
 * [Color.White] is a stand-in for a named focus-border token that does not exist yet.
 */
internal val DefaultTileColors = TileColors(
    focusBorder = Color.White,
)

/** White on dark backgrounds, black on light ones, so the label stays readable. */
internal fun tileLabelColor(background: Color): Color =
    if (background.luminance() < TILE_LABEL_LUMINANCE_THRESHOLD) Color.White else Color.Black

/**
 * Label color on a gradient tile (see [tileGradient]), checked against the dark corner, where the label starts.
 * Keeps [tileLabelColor] when it has enough contrast there, otherwise takes the better of white and black.
 */
internal fun gradientLabelColor(background: Color): Color {
    val corner = background.mixedWith(Color.Black, TILE_GRADIENT_DARKEN)
    val usual = tileLabelColor(background)
    val other = if (usual == Color.White) Color.Black else Color.White
    val usualContrast = contrast(usual, corner)
    return if (usualContrast >= TILE_LABEL_MIN_CONTRAST || usualContrast >= contrast(other, corner)) usual else other
}

/**
 * Diagonal gradient of a home grid tile, from a darker tone of [background] at the bottom-left corner to a lighter
 * one at the top-right. App tiles and the built-in ones use it, except wallpapers and wide tiles with a banner. A
 * translucent [background] keeps its color and changes its alpha instead, from more to less see-through: it is white,
 * so a lighter tone would not show. The infinite coordinates mean the far edges of the area, so it fits any tile
 * size. The brush keeps its shader for the last size drawn: remember one per tile, do not share it between tiles.
 */
internal fun tileGradient(background: Color): Brush = Brush.linearGradient(
    colors = if (background.alpha < 1f) {
        listOf(
            background.copy(alpha = background.alpha * TILE_GRADIENT_ALPHA_LOW),
            background.copy(alpha = (background.alpha * TILE_GRADIENT_ALPHA_HIGH).coerceAtMost(1f)),
        )
    } else {
        listOf(
            background.mixedWith(Color.Black, TILE_GRADIENT_DARKEN),
            background.mixedWith(Color.White, TILE_GRADIENT_LIGHTEN),
        )
    },
    start = Offset(0f, Float.POSITIVE_INFINITY),
    end = Offset(Float.POSITIVE_INFINITY, 0f),
)

/**
 * This color moved by [fraction] towards [target], per sRGB channel. This keeps the hue, and unlike a perceptual
 * mix it still gives a visible step on a nearly black color.
 */
private fun Color.mixedWith(target: Color, fraction: Float): Color = Color(
    red = red + (target.red - red) * fraction,
    green = green + (target.green - green) * fraction,
    blue = blue + (target.blue - blue) * fraction,
    alpha = alpha,
)

/** Added to each luminance in the WCAG contrast formula. */
private const val CONTRAST_FLARE = 0.05f

/** WCAG contrast ratio of two opaque colors, from 1 to 21. */
private fun contrast(a: Color, b: Color): Float {
    val first = a.luminance() + CONTRAST_FLARE
    val second = b.luminance() + CONTRAST_FLARE
    return maxOf(first, second) / minOf(first, second)
}

/**
 * Background per tile, keyed by [LauncherItem.key]. An app uses its dominant icon color, else its
 * mapped accent, else an accent chosen from its packageName. Only an app tile that shows its banner (see
 * [tileBanner]) uses the banner's edge color first, when it has one, so the banner blends in. Folders and "more apps" use
 * [FOLDER_BACKGROUND]. The clock uses [AccentBlue]. Nothing depends on list order, so moving an app
 * to another section does not change any other tile's color.
 */
internal fun assignTileBackgrounds(items: List<LauncherItem>): Map<String, Color> {
    val backgrounds = HashMap<String, Color>(items.size)
    for (item in items) {
        backgrounds[item.key] = when (item) {
            is FolderEntry, is MoreAppsEntry -> FOLDER_BACKGROUND
            is ClockEntry -> AccentBlue
            is WeeklyWeatherEntry -> WEEKLY_WEATHER_BACKGROUND
            is SystemEntry -> SYSTEM_TILE_BACKGROUND
            is WallpapersEntry -> WALLPAPERS_TILE_BACKGROUND
            is NetworkEntry -> NETWORK_TILE_BACKGROUND
            is SimpleClockEntry -> SIMPLE_CLOCK_BACKGROUND
            is CalendarEntry -> CALENDAR_TILE_BACKGROUND
            is RecentAppsEntry -> RECENT_APPS_BACKGROUND
            is AppEntry -> appBackground(item.app)
        }
    }
    return backgrounds
}

private fun appBackground(app: AppItem): Color {
    val bannerColor = if (app.tileBanner() != null) app.bannerColor else null
    return (bannerColor ?: app.dominantColor)?.let { Color(it) }
        ?: TILE_ACCENT_BY_PACKAGE[app.packageName]
        ?: accentFor(app.packageName)
}

/** Accent for an app with no dominant and no mapped color: fixed for a given packageName. */
private fun accentFor(packageName: String): Color =
    TILE_ACCENT_CYCLE[(packageName.hashCode() and Int.MAX_VALUE) % TILE_ACCENT_CYCLE.size]
