package com.example.launchermetro.ui.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Sizes and colors for the launcher overlays (tile options, folder, side menu, app list).
// Flat colors only (AGENTS.md §4). Colors are placeholders until the palette is confirmed (§7 Q5).

internal val OVERLAY_SCRIM_COLOR = Color(0xCC000000)
internal val OVERLAY_PANEL_COLOR = Color(0xFF101418)
// Folder panel: a mid gray at 85%, so white text reads over the grid. Not FOLDER_BACKGROUND itself:
// it is white at 25% alpha, and copying it with a higher alpha would give near-white.
internal val OVERLAY_FOLDER_PANEL_COLOR = Color(0xFF555B61).copy(alpha = 0.85f)
internal val OVERLAY_FOCUS_FILL = Color(0x40FFFFFF)
internal val OVERLAY_FIELD_FILL = Color(0x26FFFFFF)
internal val OVERLAY_FOCUS_BORDER = Color.White
internal val OVERLAY_TEXT_COLOR = Color.White

internal val OVERLAY_FOCUS_BORDER_WIDTH = 2.dp
// Compact menus, like a Windows context menu (device test, 360 dp screen): rows 40 dp, text 16 sp.
internal val OVERLAY_PANEL_PADDING = 8.dp
// Folder panel: wider margin around the 4-cell app grid (the grid width comes from TileLayoutConfig).
internal val FOLDER_PANEL_PADDING = 16.dp
// Free space kept between the folder panel and the screen edge when a narrow window scales the panel down (portrait).
internal val FOLDER_PANEL_SCREEN_MARGIN = 8.dp

/** Rows an open folder shows on phones when they fit the screen (the TV shows 2). */
internal const val FOLDER_PHONE_ROWS = 3
// Top bar in portrait: smaller side margin so up to 5 icons plus the magnifier fit 320 dp. Icon size stays.
internal val SETTINGS_SIDE_PADDING_PORTRAIT = 12.dp
internal val OVERLAY_PANEL_SPACING = 4.dp
internal val OVERLAY_DIALOG_WIDTH = 300.dp
internal const val OVERLAY_FOLDER_HEIGHT_FRACTION = 0.8f
internal val OVERLAY_SIDE_MENU_WIDTH = 260.dp
internal val OVERLAY_ROW_HEIGHT = 40.dp
internal val OVERLAY_ROW_PADDING = 12.dp
internal val OVERLAY_BUTTON_SIZE = 36.dp
internal val OVERLAY_VALUE_WIDTH = 32.dp
/** A value that is a word ("Cuadrados"): the widest that leaves room for the row's label. */
internal val OVERLAY_WIDE_VALUE_WIDTH = 92.dp
internal val OVERLAY_SWATCH_SIZE = 28.dp
internal val OVERLAY_SWATCH_SPACING = 4.dp
internal val OVERLAY_SELECTED_MARK_SIZE = 8.dp
// Gap below the status bar; the status bar inset itself is added by padding in SettingsBar.
internal val SETTINGS_BAR_TOP_MARGIN = 8.dp
internal val OVERLAY_DROPDOWN_WIDTH = 260.dp
internal val OVERLAY_SETUP_PANEL_WIDTH = 320.dp
// Space between a tile or the gear and a dropdown placed beside it.
internal val DROPDOWN_GAP = 4.dp
internal val OVERLAY_ICON_SIZE = 20.dp
// App list checkbox: square outline, with a filled square when the app is shown on the home screen.
internal val OVERLAY_CHECKBOX_SIZE = 20.dp
internal val OVERLAY_CHECK_MARK_SIZE = 12.dp
internal val OVERLAY_ICON_STROKE = 1.5.dp
// Size-row glyph shapes (width:height). The square uses SIZE_GLYPH_SQUARE_SIDE of the icon slot.
internal const val SIZE_GLYPH_SQUARE = 1f
internal const val SIZE_GLYPH_WIDE = 2f
internal const val SIZE_GLYPH_WIDEST = 3f
internal const val SIZE_GLYPH_SQUARE_SIDE = 0.65f
// Gear keeps its own size; it does not follow the menu text scale. Its layout box is 40 dp; the touch target is larger, see BarIcon.
internal val SETTINGS_GEAR_SIZE = 28.dp
internal val SETTINGS_TOUCH_SIZE = 40.dp
internal val SETTINGS_SIDE_PADDING_MIN = 0.dp
// Flat Metro switch: gray track when off, accent when on; both states keep a square knob.
internal val OVERLAY_SWITCH_OFF_COLOR = Color(0xFF777777)
internal const val VPN_OFF_GLYPH_ALPHA = 0.55f
// Setup bell badge: a clear "i" disc in the bell's top-right corner.
internal val SETUP_BADGE_RADIUS = 9.dp
internal val SETUP_BADGE_MARGIN = 2.dp
internal val SETUP_BADGE_STEM_WIDTH = 2.2.dp
internal val SETUP_BADGE_DOT_RADIUS = 1.4.dp
// Move mode "Confirm" button: flat accent fill and the room around its label.
internal val EDIT_CONFIRM_FILL = com.example.launchermetro.ui.theme.AccentBlue
internal val EDIT_CONFIRM_PADDING = 20.dp
// Space between a bar icon's focus frame and its centered glyph, on each side.
internal val SETTINGS_GLYPH_INSET = (SETTINGS_TOUCH_SIZE - SETTINGS_GEAR_SIZE) / 2
// Opening animation of menus and panels: a fade with a short slide down into place (max 200 ms, AGENTS.md §4).
internal const val MENU_OPEN_DURATION_MS = 150
internal val MENU_OPEN_SLIDE = 8.dp
// How long tile focus reports are held after a panel closes, if the restored tile never reports.
internal const val FOCUS_RESTORE_TIMEOUT_MS = 500L
// Section names: the input stops at this many characters.
internal const val SECTION_NAME_MAX_CHARS = 24
// App search: same cells as an open folder, more of them.
internal const val SEARCH_MAX_COLUMNS = 6
internal const val SEARCH_VISIBLE_ROWS = 3
internal const val SEARCH_HINT_ALPHA = 0.6f
// City picker for the clock-weather tile.
internal val CITY_PANEL_TOP_MARGIN = 40.dp
internal val CITY_RESULTS_MAX_HEIGHT = 160.dp
internal val CITY_ATTRIBUTION_SIZE = 12.sp
internal const val CITY_SEARCH_DEBOUNCE_MS = 400L
internal const val CITY_MIN_QUERY_LENGTH = 2
internal const val OVERLAY_FOLDER_WIDTH_FRACTION = 0.9f
internal const val FOLDER_GRID_COLUMNS = 4
internal val OVERLAY_FOLDER_ICON_SIZE = 96.dp
internal val OVERLAY_FOLDER_LABEL_PADDING = 12.dp

internal val OVERLAY_TITLE_SIZE = 18.sp
internal val OVERLAY_TEXT_SIZE = 16.sp

// Folder, recent apps and search: grow from the source, shrink back to it. Closing is shorter than opening.
internal const val PANEL_OPEN_DURATION_MS = 180
internal const val PANEL_CLOSE_DURATION_MS = 140
// Smallest start scale when the panel grows from a known source (it starts about the source size), and the start scale
// when it only fades around its own centre.
internal const val PANEL_MIN_START_SCALE = 0.08f
internal const val PANEL_FALLBACK_SCALE = 0.9f

// "+" dropdown of an empty slot: the list scrolls past this height; headings are small and low contrast.
internal val SLOT_LIST_MAX_HEIGHT = 320.dp
internal val SLOT_HEADING_SIZE = 12.sp
internal const val SLOT_HEADING_ALPHA = 0.6f

// Retries (one per frame) of the focus request on the magnifier after the search panel closes.
internal const val SEARCH_ICON_FOCUS_RETRIES = 3

internal const val SETUP_BODY_ALPHA = 0.75f

// If the HOME role request returns without a role this fast, open home settings instead.
internal const val ROLE_REQUEST_FALLBACK_MS = 1000L

// Cover behind the system's translucent "default home" screens (see SystemScreenCover.kt).
internal val SYSTEM_SCREEN_COVER_COLOR = Color(0xFF101418) // opaque, same tone as OVERLAY_PANEL_COLOR
internal const val SYSTEM_SCREEN_COVER_ARM_TIMEOUT_MS = 3000L // launch never reached: cover removed
internal const val SYSTEM_SCREEN_COVER_LAUNCH_TIMEOUT_MS = 2000L // launched but we were never paused: cover removed

// Thin faint line between consecutive menu rows and under a panel title (see MenuSeparators.kt): drawn in the gap, so
// no height changes. At least one physical pixel.
internal val OVERLAY_SEPARATOR_WIDTH = 1.dp
internal const val OVERLAY_SEPARATOR_ALPHA = 0.14f
internal val OVERLAY_SEPARATOR_COLOR = Color.White.copy(alpha = OVERLAY_SEPARATOR_ALPHA)

// Scroll bar of the panels (OverlayPanel): thin, flat and square, drawn only while the content does not fit.
internal val OVERLAY_SCROLLBAR_WIDTH = 3.dp
internal val OVERLAY_SCROLLBAR_MIN_THUMB = 16.dp
internal val OVERLAY_SCROLLBAR_TRACK_COLOR = Color(0x33FFFFFF)
internal val OVERLAY_SCROLLBAR_THUMB_COLOR = Color(0xCCFFFFFF)
