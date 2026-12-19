package com.example.launchermetro.data

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * A launchable app. Identity is [packageName]. [icon] is null until its icon has loaded,
 * and is sized to [APP_ICON_SIZE_PX]. [dominantColor] is ARGB (alpha 255), or null when the
 * icon has too few usable pixels to pick a color from. [wide] is the effective size: true for a
 * 2-cell tile, false for a 1-cell tile. It is the user override when set, else the default list.
 * [banner] is the app's Android TV banner, at most [BANNER_MAX_WIDTH_PX] x [BANNER_MAX_HEIGHT_PX].
 * It is loaded only while [wide] is true, so it is null for short tiles, for apps without a
 * banner, and until it has loaded; the tile keeps its icon then. [bannerColor] is ARGB (alpha 255),
 * the color that continues the banner at its left and right edges, white and black included, or
 * null when those edges are mostly transparent or there is no banner.
 */
@Immutable
data class AppItem(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val dominantColor: Int?,
    val wide: Boolean,
    val banner: ImageBitmap? = null,
    val bannerColor: Int? = null,
)
