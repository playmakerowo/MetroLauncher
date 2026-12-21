package com.example.launchermetro.data

import androidx.compose.runtime.Immutable

/** Grid density is clamped to this range. */
internal const val MIN_CELLS_PER_COLUMN = 3
internal const val MAX_CELLS_PER_COLUMN = 6
internal const val DEFAULT_CELLS_PER_COLUMN = 4

/** Portrait grid width in cells, clamped to this range. Independent from the landscape density. */
internal const val MIN_PORTRAIT_COLUMNS = 3
internal const val MAX_PORTRAIT_COLUMNS = 6
internal const val DEFAULT_PORTRAIT_COLUMNS = 4

/** Number of navigation sounds to choose from. */
const val NAVIGATION_SOUND_COUNT = 4

/** Sound chosen on a new install, and the one an unknown stored choice becomes. */
const val DEFAULT_NAVIGATION_SOUND_CHOICE = 3

/** Navigation sound volume limits and step, in percent. */
const val NAVIGATION_SOUND_VOLUME_MIN = 10
const val NAVIGATION_SOUND_VOLUME_MAX = 100
const val NAVIGATION_SOUND_VOLUME_STEP = 10

/** Cells used by the clock-weather tile: 2x1 or 2x2. */
internal const val CLOCK_CELLS_SMALL = 2
internal const val CLOCK_CELLS_LARGE = 4

/** Width in cells of the weekly weather tile. */
internal const val WEEK_CELLS_SMALL = 2
internal const val WEEK_CELLS_LARGE = 3

/**
 * User-visible launcher options. [backgroundIndex] selects a background, 0 is the default.
 * [suggestedWallpaper] is the id of a wallpaper drawn by the UI, or null when none is chosen.
 * [clockCells] is [CLOCK_CELLS_SMALL] or [CLOCK_CELLS_LARGE].
 * [weekCells] is [WEEK_CELLS_SMALL] or [WEEK_CELLS_LARGE].
 * Animations are switched on or off one by one:
 * [tileAnimations] is only the arrive and leave effect of far tiles at the right edge while the
 * grid scrolls, [moveAnimations] makes tiles slide while one is moved, and [menuAnimations] opens
 * menus and panels with a light animation.
 */
@Immutable
data class LauncherSettings(
    val cellsPerColumn: Int = DEFAULT_CELLS_PER_COLUMN,
    /** Cells per row in portrait, [MIN_PORTRAIT_COLUMNS]..[MAX_PORTRAIT_COLUMNS]. */
    val portraitColumns: Int = DEFAULT_PORTRAIT_COLUMNS,
    val backgroundIndex: Int = 0,
    val suggestedWallpaper: String? = null,
    val clockCells: Int = CLOCK_CELLS_LARGE,
    val weekCells: Int = WEEK_CELLS_LARGE,
    val tileAnimations: Boolean = true,
    val moveAnimations: Boolean = true,
    val menuAnimations: Boolean = true,
    /** Entrance animation of the home screen. */
    val animateEntrance: Boolean = true,
    /** Top bar icons the user can hide. The gear has no setting: it can never be hidden. */
    val showUserIcon: Boolean = true,
    val showSetupIcon: Boolean = true,
    val showVpnIcon: Boolean = true,
    val showSearchIcon: Boolean = true,
    val showNetworkIcon: Boolean = true,
    val showReorderIcon: Boolean = true,
    /** Navigation sound when moving between options with the remote. */
    val navigationSound: Boolean = true,
    /** Which navigation sound plays, 1..[NAVIGATION_SOUND_COUNT]. */
    val navigationSoundChoice: Int = DEFAULT_NAVIGATION_SOUND_CHOICE,
    /** Navigation sound volume in percent, [NAVIGATION_SOUND_VOLUME_MIN]..[NAVIGATION_SOUND_VOLUME_MAX] in steps of [NAVIGATION_SOUND_VOLUME_STEP]. */
    val navigationSoundVolume: Int = 50,
    /** Corner rounding in dp, [CORNER_RADIUS_DP_MIN]..[CORNER_RADIUS_DP_MAX] in steps of [CORNER_RADIUS_DP_STEP]. */
    val cornerRadiusDp: Int = CORNER_RADIUS_DP_DEFAULT,
)
