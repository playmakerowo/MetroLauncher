package com.example.launchermetro.data

/**
 * Edge length in pixels of cached app icons. Placeholder: must match the tile icon size
 * once the grid unit is confirmed (AGENTS.md §7 Q2).
 */
internal const val APP_ICON_SIZE_PX = 128

/** Largest size in pixels of a cached app banner (Android TV banners are 16:9). */
internal const val BANNER_MAX_WIDTH_PX = 320
internal const val BANNER_MAX_HEIGHT_PX = 180

/** Banner edge color: pixel columns read on each side, minimum alpha counted as opaque, and minimum opaque share. */
internal const val BANNER_EDGE_COLUMNS = 3
internal const val BANNER_EDGE_MIN_ALPHA = 240
internal const val BANNER_EDGE_MIN_OPAQUE_PERCENT = 50

/** Logcat tag for icon load failures. */
internal const val LOG_TAG = "AppRepository"

/** SharedPreferences file that holds the user's app order. */
internal const val ORDER_PREFS_NAME = "launcher_order"

/** Key in [ORDER_PREFS_NAME] for the comma-separated packageNames. */
internal const val ORDER_PREFS_KEY = "order"

/** SharedPreferences file that holds per-app size overrides (one boolean per packageName). */
internal const val SIZE_PREFS_NAME = "launcher_sizes"

/** SharedPreferences file that holds user folders. */
internal const val FOLDER_PREFS_NAME = "launcher_folders"

/** Key in [FOLDER_PREFS_NAME] for the encoded folder list. */
internal const val FOLDER_PREFS_KEY = "folders"

/** Prefix of [LauncherItem.key] for folders, so folder keys never collide with packageNames. */
internal const val FOLDER_KEY_PREFIX = "folder:"

/** [LauncherItem.key] of the clock tile, also used in the saved order. Never a valid packageName. */
internal const val CLOCK_KEY = "widget:clock"

/** [LauncherItem.key] of the accessory tiles, also used in the saved order. */
internal const val WEEKLY_WEATHER_KEY = "widget:week"
internal const val SYSTEM_KEY = "widget:system"
internal const val WALLPAPERS_KEY = "widget:wallpapers"

/** [LauncherItem.key] of the optional blocks. They are off until the user shows them. */
internal const val NETWORK_KEY = "widget:network"
internal const val SIMPLE_CLOCK_KEY = "widget:simple_clock"
internal const val CALENDAR_KEY = "widget:calendar"
internal const val RECENT_APPS_KEY = "widget:recent"

/** Prefix in [HIDDEN_WIDGET_PREFS_NAME] for an optional block the user turned on, followed by its key. */
internal const val WIDGET_ON_PREFIX = "on:"

/** SharedPreferences file and key of the apps opened from the launcher, comma-separated, newest first. */
internal const val RECENT_PREFS_NAME = "launcher_recent"
internal const val RECENT_PREFS_KEY = "recent"

/** Apps shown in the recent apps block, and packages kept on disk (extra ones cover uninstalled apps). */
internal const val RECENT_APPS_MAX = 8
internal const val RECENT_APPS_STORED_MAX = 16

/**
 * [LauncherItem.key] of the "Más apps" tile. Never in the saved order and never a valid packageName.
 * Its section and pin are saved like any item's, once the user places it.
 */
internal const val MORE_APPS_KEY = "widget:more"

/** SharedPreferences file that holds hidden apps (first install time per packageName). */
internal const val HIDDEN_PREFS_NAME = "launcher_hidden"

/** SharedPreferences file that holds hidden built-in tiles. */
internal const val HIDDEN_WIDGET_PREFS_NAME = "launcher_hidden_widgets"

/** SharedPreferences file that holds the sections and the section of each item. */
internal const val SECTION_PREFS_NAME = "launcher_sections"

/** Key in [SECTION_PREFS_NAME] for the JSON list of sections. */
internal const val SECTION_PREFS_KEY = "sections"

/** Prefix in [SECTION_PREFS_NAME] for one item's section id, followed by [LauncherItem.key]. */
internal const val SECTION_ITEM_PREFIX = "item:"

/**
 * Prefix in [SECTION_PREFS_NAME] for one item's pin ("column,row,stamp"), followed by
 * [LauncherItem.key]. It never starts with [SECTION_ITEM_PREFIX], so the two cannot be confused.
 */
internal const val SECTION_PIN_PREFIX = "pin:"

/** Prefix of the saved portrait order of one section: "portrait:" + section id, a JSON array of item keys. */
internal const val SECTION_PORTRAIT_PREFIX = "portrait:"

/** Prefix of the saved portrait layout of one section: "playout:" + section id, JSON {"c":columns,"p":{key:[column,row]}}. */
internal const val SECTION_PORTRAIT_LAYOUT_PREFIX = "playout:"

/** Highest row accepted in a portrait layout. */
internal const val MAX_PORTRAIT_ROW = 200

/** Most keys kept in one section's portrait order or layout. */
internal const val MAX_PORTRAIT_ORDER = 400

internal const val SECTION_NAME_MAX_LENGTH = 24

/** Largest saved size of a pinned tile, in cells. Larger saved values count as unknown. */
internal const val MAX_PIN_SPAN = 16

/** SharedPreferences file that holds launcher settings. */
internal const val SETTINGS_PREFS_NAME = "launcher_settings"

internal const val SETTINGS_KEY_CELLS_PER_COLUMN = "cells_per_column"
internal const val SETTINGS_KEY_PORTRAIT_COLUMNS = "portrait_columns"
internal const val SETTINGS_KEY_BACKGROUND_INDEX = "background_index"
internal const val SETTINGS_KEY_SUGGESTED_WALLPAPER = "suggested_wallpaper"
internal const val SETTINGS_KEY_CLOCK_CELLS = "clock_cells"
internal const val SETTINGS_KEY_WEEK_CELLS = "week_cells"
internal const val SETTINGS_KEY_TILE_ANIMATIONS = "tile_animations"
internal const val SETTINGS_KEY_MOVE_ANIMATIONS = "move_animations"
internal const val SETTINGS_KEY_MENU_ANIMATIONS = "menu_animations"
internal const val SETTINGS_KEY_ANIMATE_ENTRANCE = "animate_entrance"
internal const val SETTINGS_KEY_SHOW_USER_ICON = "show_user_icon"
internal const val SETTINGS_KEY_SHOW_SETUP_ICON = "show_setup_icon"
internal const val SETTINGS_KEY_SHOW_VPN_ICON = "show_vpn_icon"
internal const val SETTINGS_KEY_SHOW_SEARCH_ICON = "show_search_icon"
internal const val SETTINGS_KEY_SHOW_NETWORK_ICON = "show_network_icon"
internal const val SETTINGS_KEY_SHOW_REORDER_ICON = "show_reorder_icon"
internal const val SETTINGS_KEY_NAVIGATION_SOUND = "navigation_sound"
internal const val SETTINGS_KEY_NAVIGATION_SOUND_CHOICE = "navigation_sound_choice"
internal const val SETTINGS_KEY_NAVIGATION_SOUND_VOLUME = "navigation_sound_volume"
internal const val SETTINGS_KEY_CORNER_RADIUS_DP = "corner_radius_dp"

/** Corner rounding of the home grid squares, in dp. 0 is square. */
internal const val CORNER_RADIUS_DP_MIN = 0
internal const val CORNER_RADIUS_DP_MAX = 16
internal const val CORNER_RADIUS_DP_STEP = 2
internal const val CORNER_RADIUS_DP_DEFAULT = 0

/** SharedPreferences file and keys of the VPN switch. */
internal const val VPN_PREFS_NAME = "launcher_vpn"
internal const val VPN_PREFS_KEY_PACKAGE = "reconnect_package"

/** Delay between two [SystemStats] readings. */
internal const val SYSTEM_STATS_INTERVAL_MS = 10_000L

/** Logcat tag for weather failures. */
internal const val WEATHER_LOG_TAG = "WeatherStore"

/** SharedPreferences file that holds the picked city and the last weather. */
internal const val WEATHER_PREFS_NAME = "launcher_weather"
internal const val WEATHER_KEY_CITY = "city"
internal const val WEATHER_KEY_CACHE = "cache"

/** Weather younger than this is not fetched again. */
internal const val WEATHER_REFRESH_MS = 60 * 60 * 1000L

/** Delay before another attempt after a failed fetch. */
internal const val WEATHER_RETRY_MS = 10 * 60 * 1000L

/** Weather older than this is not shown. */
internal const val WEATHER_MAX_AGE_MS = 6 * 60 * 60 * 1000L

internal const val DAY_MS = 24 * 60 * 60 * 1000L

/** Max forecast days published, today included. */
internal const val WEATHER_FORECAST_DAYS = 7

/** One day more than published, so the week stays full after midnight until the next fetch. */
internal const val WEATHER_REQUESTED_DAYS = WEATHER_FORECAST_DAYS + 1

/** A last known position younger than this is used without asking for a new one. */
internal const val LOCATION_MAX_AGE_MS = 60 * 60 * 1000L

internal const val LOCATION_TIMEOUT_MS = 15_000L
internal const val GEOCODER_TIMEOUT_MS = 10_000L

/** City name when the device position has no known name. */
internal const val DEVICE_CITY_FALLBACK_NAME = "Mi ubicación"

internal const val WEATHER_TIMEOUT_MS = 10_000
internal const val WEATHER_MAX_RESPONSE_BYTES = 64 * 1024

/** Max characters kept from a search query and from names in a response. */
internal const val WEATHER_MAX_TEXT_LENGTH = 100

/** Logcat tag for wallpaper failures. */
internal const val WALLPAPER_LOG_TAG = "WallpaperStore"

/** Saved wallpaper in filesDir, and the temp file it is written to first. */
internal const val WALLPAPER_FILE_NAME = "wallpaper.jpg"
internal const val WALLPAPER_TEMP_FILE_NAME = "wallpaper.jpg.tmp"

internal const val WALLPAPER_JPEG_QUALITY = 90

/** Max decoded wallpaper pixels, as a multiple of the display's pixels. Bounds peak memory. */
internal const val WALLPAPER_MAX_DECODE_RATIO = 6

/** Max icons loaded concurrently, to keep PackageManager IPC and decoding bounded. */
internal const val ICON_LOAD_PARALLELISM = 2

/** Minimum delay between published icon batches, so the grid recomposes once per batch. */
internal const val ICON_PUBLISH_INTERVAL_MS = 300L

/** Adaptive icon foreground canvas edge (dp). The launcher mask shows only the safe zone. */
internal const val ADAPTIVE_ICON_CANVAS_DP = 108f

/** Pixels with alpha below this are ignored when picking the dominant color. */
internal const val DOMINANT_MIN_ALPHA = 128

/** Pixels whose minimum channel is above this are treated as near-white and ignored. */
internal const val DOMINANT_NEAR_WHITE_MIN_CHANNEL = 230

/** Pixels whose maximum channel is below this are treated as near-black and ignored. */
internal const val DOMINANT_NEAR_BLACK_MAX_CHANNEL = 25

/** Minimum percent of all icon pixels that must survive filtering, else no dominant color. */
internal const val DOMINANT_MIN_SAMPLE_PERCENT = 5
