package com.example.launchermetro.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Launcher options in SharedPreferences. The saved values are read in the constructor. The file
 * is small, so construct this off the main thread when possible.
 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        SETTINGS_PREFS_NAME,
        Context.MODE_PRIVATE,
    )
    private val lock = Any()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<LauncherSettings> = _settings.asStateFlow()

    /** Sets the portrait width, clamped to [MIN_PORTRAIT_COLUMNS]..[MAX_PORTRAIT_COLUMNS]. Saved layouts are not touched. */
    fun setPortraitColumns(n: Int) {
        update { it.copy(portraitColumns = n.coerceIn(MIN_PORTRAIT_COLUMNS, MAX_PORTRAIT_COLUMNS)) }
    }

    /** Sets the grid density, clamped to [MIN_CELLS_PER_COLUMN]..[MAX_CELLS_PER_COLUMN]. */
    fun setCellsPerColumn(n: Int) {
        update { it.copy(cellsPerColumn = n.coerceIn(MIN_CELLS_PER_COLUMN, MAX_CELLS_PER_COLUMN)) }
    }

    /** Selects a background color and clears the suggested wallpaper. */
    fun setBackgroundIndex(i: Int) {
        update { it.copy(backgroundIndex = i, suggestedWallpaper = null) }
    }

    /** Sets the suggested wallpaper, or clears it with null. [id] is stored as is. */
    fun setSuggestedWallpaper(id: String?) {
        update { it.copy(suggestedWallpaper = id) }
    }

    /** Sets the clock tile size. Anything but [CLOCK_CELLS_SMALL] becomes [CLOCK_CELLS_LARGE]. */
    fun setClockCells(cells: Int) {
        update { it.copy(clockCells = validClockCells(cells)) }
    }

    /** Sets the weekly weather width. Anything but [WEEK_CELLS_SMALL] becomes [WEEK_CELLS_LARGE]. */
    fun setWeekCells(cells: Int) {
        update { it.copy(weekCells = validWeekCells(cells)) }
    }

    /** Sets only the right-edge arrive and leave effect of far tiles. */
    fun setTileAnimations(enabled: Boolean) {
        update { it.copy(tileAnimations = enabled) }
    }

    /** Sets the slide animation of tiles while one is moved. */
    fun setMoveAnimations(enabled: Boolean) {
        update { it.copy(moveAnimations = enabled) }
    }

    /** Sets the light open animation of menus and panels. */
    fun setMenuAnimations(enabled: Boolean) {
        update { it.copy(menuAnimations = enabled) }
    }

    /** Sets the entrance animation of the home screen. */
    fun setAnimateEntrance(enabled: Boolean) {
        update { it.copy(animateEntrance = enabled) }
    }

    fun setShowUserIcon(show: Boolean) {
        update { it.copy(showUserIcon = show) }
    }

    fun setShowSetupIcon(show: Boolean) {
        update { it.copy(showSetupIcon = show) }
    }

    fun setShowVpnIcon(show: Boolean) {
        update { it.copy(showVpnIcon = show) }
    }

    fun setShowSearchIcon(show: Boolean) {
        update { it.copy(showSearchIcon = show) }
    }

    fun setShowNetworkIcon(show: Boolean) {
        update { it.copy(showNetworkIcon = show) }
    }

    fun setShowReorderIcon(show: Boolean) {
        update { it.copy(showReorderIcon = show) }
    }

    fun setNavigationSound(enabled: Boolean) {
        update { it.copy(navigationSound = enabled) }
    }

    /** Sets which sound plays. An unknown choice becomes [DEFAULT_NAVIGATION_SOUND_CHOICE]. */
    fun setNavigationSoundChoice(choice: Int) {
        update { it.copy(navigationSoundChoice = validSoundChoice(choice)) }
    }

    /** Sets the volume in percent, rounded to the step and kept inside the limits. */
    fun setNavigationSoundVolume(percent: Int) {
        update { it.copy(navigationSoundVolume = validSoundVolume(percent)) }
    }

    /** Sets the corner rounding in dp, rounded to the step and kept inside the limits. */
    fun setCornerRadiusDp(dp: Int) {
        update { it.copy(cornerRadiusDp = validCornerRadiusDp(dp)) }
    }

    private fun validCornerRadiusDp(dp: Int): Int =
        (Math.round(dp / CORNER_RADIUS_DP_STEP.toFloat()) * CORNER_RADIUS_DP_STEP)
            .coerceIn(CORNER_RADIUS_DP_MIN, CORNER_RADIUS_DP_MAX)

    private fun validSoundChoice(choice: Int): Int =
        if (choice in 1..NAVIGATION_SOUND_COUNT) choice else DEFAULT_NAVIGATION_SOUND_CHOICE

    private fun validSoundVolume(percent: Int): Int =
        (Math.round(percent / NAVIGATION_SOUND_VOLUME_STEP.toFloat()) * NAVIGATION_SOUND_VOLUME_STEP)
            .coerceIn(NAVIGATION_SOUND_VOLUME_MIN, NAVIGATION_SOUND_VOLUME_MAX)

    private fun validClockCells(cells: Int): Int =
        if (cells == CLOCK_CELLS_SMALL) CLOCK_CELLS_SMALL else CLOCK_CELLS_LARGE

    private fun validWeekCells(cells: Int): Int =
        if (cells == WEEK_CELLS_SMALL) WEEK_CELLS_SMALL else WEEK_CELLS_LARGE

    private fun update(transform: (LauncherSettings) -> LauncherSettings) {
        synchronized(lock) {
            val next = transform(_settings.value)
            _settings.value = next
            prefs.edit {
                putInt(SETTINGS_KEY_CELLS_PER_COLUMN, next.cellsPerColumn)
                putInt(SETTINGS_KEY_PORTRAIT_COLUMNS, next.portraitColumns)
                putInt(SETTINGS_KEY_BACKGROUND_INDEX, next.backgroundIndex)
                // A null value removes the key.
                putString(SETTINGS_KEY_SUGGESTED_WALLPAPER, next.suggestedWallpaper)
                putInt(SETTINGS_KEY_CLOCK_CELLS, next.clockCells)
                putInt(SETTINGS_KEY_WEEK_CELLS, next.weekCells)
                putBoolean(SETTINGS_KEY_TILE_ANIMATIONS, next.tileAnimations)
                putBoolean(SETTINGS_KEY_MOVE_ANIMATIONS, next.moveAnimations)
                putBoolean(SETTINGS_KEY_MENU_ANIMATIONS, next.menuAnimations)
                putBoolean(SETTINGS_KEY_ANIMATE_ENTRANCE, next.animateEntrance)
                putBoolean(SETTINGS_KEY_SHOW_USER_ICON, next.showUserIcon)
                putBoolean(SETTINGS_KEY_SHOW_SETUP_ICON, next.showSetupIcon)
                putBoolean(SETTINGS_KEY_SHOW_VPN_ICON, next.showVpnIcon)
                putBoolean(SETTINGS_KEY_SHOW_SEARCH_ICON, next.showSearchIcon)
                putBoolean(SETTINGS_KEY_SHOW_NETWORK_ICON, next.showNetworkIcon)
                putBoolean(SETTINGS_KEY_SHOW_REORDER_ICON, next.showReorderIcon)
                putBoolean(SETTINGS_KEY_NAVIGATION_SOUND, next.navigationSound)
                putInt(SETTINGS_KEY_NAVIGATION_SOUND_CHOICE, next.navigationSoundChoice)
                putInt(SETTINGS_KEY_NAVIGATION_SOUND_VOLUME, next.navigationSoundVolume)
                putInt(SETTINGS_KEY_CORNER_RADIUS_DP, next.cornerRadiusDp)
            }
        }
    }

    private fun readSettings(): LauncherSettings {
        val defaults = LauncherSettings()
        return LauncherSettings(
            cellsPerColumn = prefs.getInt(SETTINGS_KEY_CELLS_PER_COLUMN, defaults.cellsPerColumn)
                .coerceIn(MIN_CELLS_PER_COLUMN, MAX_CELLS_PER_COLUMN),
            portraitColumns = prefs.getInt(SETTINGS_KEY_PORTRAIT_COLUMNS, defaults.portraitColumns)
                .coerceIn(MIN_PORTRAIT_COLUMNS, MAX_PORTRAIT_COLUMNS),
            backgroundIndex = prefs.getInt(SETTINGS_KEY_BACKGROUND_INDEX, defaults.backgroundIndex),
            suggestedWallpaper = prefs.getString(SETTINGS_KEY_SUGGESTED_WALLPAPER, null),
            clockCells = validClockCells(prefs.getInt(SETTINGS_KEY_CLOCK_CELLS, defaults.clockCells)),
            weekCells = validWeekCells(prefs.getInt(SETTINGS_KEY_WEEK_CELLS, defaults.weekCells)),
            tileAnimations = prefs.getBoolean(SETTINGS_KEY_TILE_ANIMATIONS, defaults.tileAnimations),
            moveAnimations = prefs.getBoolean(SETTINGS_KEY_MOVE_ANIMATIONS, defaults.moveAnimations),
            menuAnimations = prefs.getBoolean(SETTINGS_KEY_MENU_ANIMATIONS, defaults.menuAnimations),
            animateEntrance = prefs.getBoolean(SETTINGS_KEY_ANIMATE_ENTRANCE, defaults.animateEntrance),
            showUserIcon = prefs.getBoolean(SETTINGS_KEY_SHOW_USER_ICON, defaults.showUserIcon),
            showSetupIcon = prefs.getBoolean(SETTINGS_KEY_SHOW_SETUP_ICON, defaults.showSetupIcon),
            showVpnIcon = prefs.getBoolean(SETTINGS_KEY_SHOW_VPN_ICON, defaults.showVpnIcon),
            showSearchIcon = prefs.getBoolean(SETTINGS_KEY_SHOW_SEARCH_ICON, defaults.showSearchIcon),
            showNetworkIcon = prefs.getBoolean(SETTINGS_KEY_SHOW_NETWORK_ICON, defaults.showNetworkIcon),
            showReorderIcon = prefs.getBoolean(SETTINGS_KEY_SHOW_REORDER_ICON, defaults.showReorderIcon),
            navigationSound = prefs.getBoolean(SETTINGS_KEY_NAVIGATION_SOUND, defaults.navigationSound),
            navigationSoundChoice = validSoundChoice(
                prefs.getInt(SETTINGS_KEY_NAVIGATION_SOUND_CHOICE, defaults.navigationSoundChoice),
            ),
            navigationSoundVolume = validSoundVolume(
                prefs.getInt(SETTINGS_KEY_NAVIGATION_SOUND_VOLUME, defaults.navigationSoundVolume),
            ),
            cornerRadiusDp = validCornerRadiusDp(
                prefs.getInt(SETTINGS_KEY_CORNER_RADIUS_DP, defaults.cornerRadiusDp),
            ),
        )
    }
}
