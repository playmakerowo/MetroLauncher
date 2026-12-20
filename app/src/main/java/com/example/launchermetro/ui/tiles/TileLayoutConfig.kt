package com.example.launchermetro.ui.tiles

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.launchermetro.ui.theme.AccentBlue
import com.example.launchermetro.ui.theme.AccentGreen
import com.example.launchermetro.ui.theme.AccentLightBlue
import com.example.launchermetro.ui.theme.AccentPurple
import com.example.launchermetro.ui.theme.AccentRed
import com.example.launchermetro.ui.theme.AccentYellow

/** Width of a short tile, in grid columns. */
internal const val SHORT_TILE_SPAN = 1

/** Width of a long tile, in grid columns (AGENTS.md §7 Q14). */
internal const val LONG_TILE_SPAN = 2

/** Space between cells, both within a column and between columns (AGENTS.md §7 Q14). */
internal val TILE_GUTTER: Dp = 8.dp

/** Overscan padding around the grid. Placeholder value. */
internal val GRID_PADDING_HORIZONTAL: Dp = 48.dp
internal val GRID_PADDING_VERTICAL: Dp = 24.dp
internal val GRID_VERTICAL_PADDING_TOTAL: Dp = GRID_PADDING_VERTICAL * 2

/** Hoisted so the lazy row does not allocate padding and arrangements on every recomposition. */
internal val GRID_CONTENT_PADDING: PaddingValues = PaddingValues(
    horizontal = GRID_PADDING_HORIZONTAL,
    vertical = GRID_PADDING_VERTICAL,
)

/** Gap between grid columns in the lazy row. */
internal val GRID_ROW_ARRANGEMENT: Arrangement.HorizontalOrVertical = Arrangement.spacedBy(TILE_GUTTER)


/** Focused tile scale. Must stay ≤ 1.05 (AGENTS.md §4 focus rules). */
internal const val TILE_FOCUS_SCALE = 1.05f

/**
 * Scale of the tile picked up in move mode. Requested as 1.08; AGENTS.md §7 Q16 caps focus at 1.05.
 * Kept separate so it can be lowered in one place once the user decides.
 */
internal const val TILE_MOVING_SCALE = 1.08f
internal const val TILE_REST_SCALE = 1f

/** Focus transition length. Must stay ≤ 200 ms (AGENTS.md §4 motion rules). */
internal const val TILE_FOCUS_DURATION_MS = 150

/** Focus outline, drawn inside the tile edge: 2dp, white at about 60% alpha (AGENTS.md §7 Q16). */
internal val TILE_FOCUS_BORDER_WIDTH: Dp = 2.dp
internal const val TILE_FOCUS_OUTLINE_ALPHA = 1f

/** Outline of the tile picked up in move mode: stronger than focus, full alpha. */
internal val TILE_MOVING_BORDER_WIDTH: Dp = 3.dp
internal const val TILE_MOVING_OUTLINE_ALPHA = 1f

/** Dark line right inside the white selection line, so the selection shows on white and light tiles too. */
internal val TILE_FOCUS_INNER_WIDTH: Dp = 2.dp
internal val TILE_FOCUS_INNER_COLOR: Color = Color.Black.copy(alpha = 0.7f)

/** The held tile's version of the dark line: wider and darker. */
internal val TILE_MOVING_INNER_WIDTH: Dp = 3.dp
internal val TILE_MOVING_INNER_COLOR: Color = Color.Black.copy(alpha = 0.85f)

/** Slot selection in edit mode: the "+" in the middle, as a share of the cell edge, and its line width. */
internal const val SLOT_PLUS_FRACTION = 0.3f
internal val SLOT_PLUS_WIDTH: Dp = 3.dp

/**
 * Icon edge as a fraction of the cell edge (the tile height), centered on both axes. Derived from the
 * height, not the width, so a long tile shows the same icon size as a short one. 40% keeps the icon's
 * bottom edge above the bottom-left label band (device check, 2026-12-18). Folder mini-grids use the
 * same square, so they also stay out of the label band.
 */
internal const val TILE_ICON_SIZE_FRACTION = 0.4f

/** Folder tile background: soft translucent white-gray, the same for every folder (user, 2026-12-18). */
internal const val FOLDER_BACKGROUND_ALPHA = 0.25f
val FOLDER_BACKGROUND: Color = Color.White.copy(alpha = FOLDER_BACKGROUND_ALPHA)

/** Folder tile label: white, on the translucent folder background. */
internal val FOLDER_LABEL_COLOR: Color = Color.White

/** Folder mini-tiles: at most this many rows (user, 2026-12-18). */
internal const val FOLDER_MAX_ROWS = 2

/** Apps shown in a short folder, and the column cap for it (2 rows, so 2 columns). */
internal const val FOLDER_MAX_ICONS_SHORT = 4
internal const val FOLDER_MAX_COLUMNS_SHORT = 2

/** Apps shown in a long folder, and the column cap for it (2 rows, so 4 columns). */
internal const val FOLDER_MAX_ICONS_LONG = 8
internal const val FOLDER_MAX_COLUMNS_LONG = 4

/** Gap between folder mini-tiles, both directions. Placeholder value. */
internal val FOLDER_MINI_TILE_GAP: Dp = 4.dp

/** Icon size inside a folder mini-tile, as a fraction of the mini-tile edge. Placeholder value. */
internal const val FOLDER_MINI_ICON_FRACTION = 0.6f

/** Open folder panel: cell edge. Each cell is an app tile of this size. */
internal val FOLDER_APPS_CELL_SIZE: Dp = 96.dp

/** Rows of an open folder that are visible before it scrolls, unless the caller allows more (phones). */
internal const val FOLDER_APPS_DEFAULT_ROWS = 2

/** Open folder panel: always 4 cells wide. */
internal const val FOLDER_APPS_COLUMNS = 4

/**
 * Open folder panel: room around the grid, larger than the focus scale overhang (1.05 on 96 dp is
 * about 2.4 dp per side), so a scaled focused tile is not clipped.
 */
internal val FOLDER_APPS_EDGE_PADDING: Dp = 4.dp
internal val FOLDER_APPS_CONTENT_PADDING: PaddingValues = PaddingValues(FOLDER_APPS_EDGE_PADDING)

/** Open folder panel: 4 cells plus gutters plus edge padding. */
internal val FOLDER_APPS_WIDTH: Dp =
    FOLDER_APPS_CELL_SIZE * FOLDER_APPS_COLUMNS + TILE_GUTTER * (FOLDER_APPS_COLUMNS - 1) + FOLDER_APPS_EDGE_PADDING * 2

/** Open folder panel height for [rows] rows of apps (at least one): cells, gutters between them and the edge padding. */
internal fun folderAppsHeight(rows: Int): Dp =
    FOLDER_APPS_CELL_SIZE * rows.coerceAtLeast(1) + TILE_GUTTER * (rows.coerceAtLeast(1) - 1) + FOLDER_APPS_EDGE_PADDING * 2

/** Gap between cells of the open folder panel, both directions. Hoisted, not per recomposition. */
internal val FOLDER_APPS_ARRANGEMENT: Arrangement.HorizontalOrVertical = Arrangement.spacedBy(TILE_GUTTER)

/** Gap between sections (AGENTS.md §4, 2026-12-18): about 4 gutters, clearly wider than the gutter inside a section. */
internal val SECTION_GAP: Dp = TILE_GUTTER * 4

/** Band above the tiles for a section subtitle. Reserved once for the whole grid, so all tiles stay aligned. */
internal val SECTION_TITLE_BAND: Dp = 20.dp

/** A subtitle may be this many cells wide before it is cut with an ellipsis. */
internal const val SECTION_TITLE_MAX_CELLS = 4

/** Label is always one line; longer text is cut with an ellipsis. */
internal const val TILE_LABEL_MAX_LINES = 1

/** Label font size. Small, single line, bottom-left corner (AGENTS.md §4, 2026-12-18). Placeholder value. */
internal val TILE_LABEL_FONT_SIZE: TextUnit = 11.sp

/** Label line height. Tight, so the label band at the bottom stays short. */
internal val TILE_LABEL_LINE_HEIGHT: TextUnit = 13.sp

/** Label inset from the bottom-left corner of the tile. */
internal val TILE_LABEL_PADDING_HORIZONTAL: Dp = 6.dp
internal val TILE_LABEL_PADDING_VERTICAL: Dp = 4.dp

/** Backgrounds with relative luminance below this get a white label, others black. Placeholder value. */
internal const val TILE_LABEL_LUMINANCE_THRESHOLD = 0.6f

/**
 * Home grid tiles: how far the gradient goes from the tile's color towards black (bottom-left corner) and towards
 * white (top-right corner). Subtle (user, 2026-12-18: exception to the flat-tile rule; see [tileGradient]).
 */
internal const val TILE_GRADIENT_DARKEN = 0.14f
internal const val TILE_GRADIENT_LIGHTEN = 0.14f

/**
 * The same gradient on translucent tiles (system, "more apps", folders). Their color is white, so the alpha changes
 * instead: these multiply it at the bottom-left and top-right corners. The range leans to the low side, so white
 * text stays readable in the light corner.
 */
internal const val TILE_GRADIENT_ALPHA_LOW = 0.55f
internal const val TILE_GRADIENT_ALPHA_HIGH = 1.2f

/** Contrast a label needs over the dark corner of a gradient tile to keep its usual color (WCAG AA, small text). */
internal const val TILE_LABEL_MIN_CONTRAST = 4.5f

/** Label font. System font, light weight (AGENTS.md §4). Font choice pending §7 Q5. */
internal val TILE_LABEL_FONT_FAMILY: FontFamily = FontFamily.Default
internal val TILE_LABEL_FONT_WEIGHT: FontWeight = FontWeight.Light

/**
 * Label text style, hoisted. Font padding is off so the line box is exactly [TILE_LABEL_LINE_HEIGHT].
 * Declared after the font values it reads: top-level properties initialize in declaration order.
 */
internal val TILE_LABEL_STYLE: TextStyle = TextStyle(
    fontFamily = TILE_LABEL_FONT_FAMILY,
    fontWeight = TILE_LABEL_FONT_WEIGHT,
    fontSize = TILE_LABEL_FONT_SIZE,
    lineHeight = TILE_LABEL_LINE_HEIGHT,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/** Subtitle: small, light, white at about 70% alpha, one line. Declared after the font values it reads. */
internal val SECTION_TITLE_COLOR: Color = Color.White.copy(alpha = 0.7f)
internal val SECTION_TITLE_FONT_SIZE: TextUnit = 13.sp
internal val SECTION_TITLE_LINE_HEIGHT: TextUnit = 16.sp
internal val SECTION_TITLE_STYLE: TextStyle = TextStyle(
    fontFamily = TILE_LABEL_FONT_FAMILY,
    fontWeight = FontWeight.Light,
    fontSize = SECTION_TITLE_FONT_SIZE,
    lineHeight = SECTION_TITLE_LINE_HEIGHT,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/**
 * Accent per package. Apps listed here keep their accent. Every other app takes the next entry of
 * [TILE_ACCENT_CYCLE] in list order. Fixed mapping, not user-configurable (AGENTS.md §7 Q14).
 */
internal val TILE_ACCENT_BY_PACKAGE: Map<String, Color> = mapOf(
    "com.google.android.youtube" to AccentRed,
)

/** Accent order for apps not in [TILE_ACCENT_BY_PACKAGE]. */
internal val TILE_ACCENT_CYCLE: List<Color> = listOf(
    AccentBlue,
    AccentPurple,
    AccentGreen,
    AccentLightBlue,
    AccentRed,
    AccentYellow,
)

/**
 * Packages rendered as long tiles. Every other app is short.
 * Fixed list per AGENTS.md §7 Q2. Changing it needs no code change elsewhere.
 */
internal val LONG_TILE_PACKAGES: Set<String> = setOf(
    "com.google.android.youtube",
    // TODO(AGENTS.md §7 Q14): clock-with-weather app is a long tile, but its package name is
    // unknown. Add its packageName here once it is confirmed. Do not guess it.
)

/** Clock tile at the 2x2 size: two rows high (and two columns wide, as every long tile). */
internal const val CLOCK_SQUARE_ROW_SPAN = 2

// Accessory tiles (AGENTS.md §4, R9): long built-in tiles. Colors are placeholders until §7 Q5.
internal val WEEKLY_WEATHER_BACKGROUND: Color = AccentPurple
internal val SYSTEM_TILE_BACKGROUND: Color = FOLDER_BACKGROUND
internal val WALLPAPERS_TILE_BACKGROUND: Color = FOLDER_BACKGROUND

/** Inset of accessory content, as a fraction of the tile height. Same rule as the clock tile. */
internal const val ACCESSORY_INSET_FRACTION = 0.08f

/** Weekly weather: a day column is at least this wide. The tile shows as many days as fit, up to the max. */
internal const val WEEK_MAX_DAYS = 7

/** Weekly tile: a day column is at least this share of the tile height wide. Fewer days when they would be cramped. */
internal const val WEEK_COLUMN_MIN_FRACTION = 0.55f

/**
 * Weekly tile: text size as a share of the tile height, reduced when a column is too narrow for its text.
 * The stack is three text slots of one text size, the icon ([WEEK_ICON_RATIO] text sizes) and three gaps:
 * (3 + 1.2) * 0.187 + 3 * 0.025 = 0.86 of the height. It is centered, which leaves 0.07 above and below. The text
 * starts a little inside its slot and digits have no descender, so the visible margins are about 0.09.
 */
internal const val WEEK_TEXT_FRACTION = 0.187f
internal const val WEEK_TEXT_PER_WIDTH = 2.2f

/** Weekly tile: icon edge as a multiple of the text size. Over 1, because the icons have their own margins. */
internal const val WEEK_ICON_RATIO = 1.2f

/**
 * Weekly tile: inset and gap between its lines, as shares of the tile height. The inset is smaller than the margin
 * the centered stack leaves, so rounding to whole pixels never squeezes the stack.
 */
internal const val WEEK_INSET_FRACTION = 0.05f
internal const val WEEK_GAP_FRACTION = 0.025f

internal const val DAYS_PER_WEEK = 7L

internal val WEEK_TEMP_TEXT_SIZE: TextUnit = 11.sp
internal val WEEK_TEMP_LINE_HEIGHT: TextUnit = 13.sp

/** Weekly tile below this height (5 cells) uses the compact sizes, so four days fit with no label band. */
internal val WEEK_COMPACT_MAX_HEIGHT: Dp = 60.dp
internal val WEEK_TEXT_SIZE_COMPACT: TextUnit = 9.sp
internal val WEEK_LINE_HEIGHT_COMPACT: TextUnit = 10.sp



/** System tile: text sizes and bars. GB here is 10^9 bytes, as storage vendors show it. */
internal const val BYTES_PER_GB = 1_000_000_000L
internal const val GB_TENTHS = 10L
internal const val PERCENT_SCALE = 100
internal val SYSTEM_TITLE_TEXT_SIZE: TextUnit = 10.sp
internal val SYSTEM_TITLE_LINE_HEIGHT: TextUnit = 12.sp
internal val SYSTEM_BAR_HEIGHT: Dp = 3.dp
internal val SYSTEM_BLOCK_GAP: Dp = 3.dp
internal const val SYSTEM_BAR_TRACK_ALPHA = 0.3f
internal val SYSTEM_BAR_TRACK: Color = Color.White.copy(alpha = SYSTEM_BAR_TRACK_ALPHA)
internal val SYSTEM_DETAIL_COLOR: Color = Color.White.copy(alpha = 0.8f)

/**
 * System tile tiers, chosen from the tile height so nothing clips. Full: title, bar and used / total GB
 * (about 69 dp of content). Compact: one line per block, name left and used / total GB right, plus the bar
 * (about 39 dp). Tiny: the same with smaller text and bars (about 30 dp), for 5 cells (about 52 dp).
 */
internal val SYSTEM_FULL_MIN_HEIGHT: Dp = 84.dp
internal val SYSTEM_COMPACT_MIN_HEIGHT: Dp = 60.dp
internal val SYSTEM_COMPACT_TEXT_SIZE: TextUnit = 10.sp
internal val SYSTEM_COMPACT_LINE_HEIGHT: TextUnit = 12.sp
internal val SYSTEM_COMPACT_BAR_HEIGHT: Dp = 3.dp
internal val SYSTEM_COMPACT_GAP: Dp = 3.dp
internal val SYSTEM_TINY_TEXT_SIZE: TextUnit = 9.sp
internal val SYSTEM_TINY_LINE_HEIGHT: TextUnit = 10.sp
internal val SYSTEM_TINY_BAR_HEIGHT: Dp = 2.dp
internal val SYSTEM_TINY_GAP: Dp = 2.dp

/**
 * Bar fill: flat blue up to [SYSTEM_BAR_BLUE_END_FRACTION], then a flat mix to red, flat red from
 * [SYSTEM_BAR_RED_END_FRACTION]. These are named placeholders (AGENTS.md §7 Q5), not a final palette.
 */
internal val SYSTEM_BAR_BLUE: Color = AccentBlue
internal val SYSTEM_BAR_RED: Color = AccentRed
internal const val SYSTEM_BAR_BLUE_END_FRACTION = 0.5f
internal const val SYSTEM_BAR_RED_END_FRACTION = 0.9f

/**
 * Swap is a third system block when it fits. Heights are the block's own text lines, gaps and bar at fixed font
 * scale; the minimum tile height also allows for [ACCESSORY_INSET_FRACTION] on both sides. No measuring pass:
 * the tile only compares its height with these constants.
 */
internal const val SYSTEM_THREE_BLOCKS = 3
internal val SYSTEM_FULL_BLOCK_HEIGHT: Dp = 33.dp
internal val SYSTEM_COMPACT_BLOCK_HEIGHT: Dp = 18.dp
internal val SYSTEM_TINY_BLOCK_HEIGHT: Dp = 14.dp
internal val SYSTEM_FULL_THREE_MIN_HEIGHT: Dp = systemThreeBlockMinHeight(SYSTEM_FULL_BLOCK_HEIGHT, SYSTEM_BLOCK_GAP)
internal val SYSTEM_COMPACT_THREE_MIN_HEIGHT: Dp =
    systemThreeBlockMinHeight(SYSTEM_COMPACT_BLOCK_HEIGHT, SYSTEM_COMPACT_GAP)
internal val SYSTEM_TINY_THREE_MIN_HEIGHT: Dp = systemThreeBlockMinHeight(SYSTEM_TINY_BLOCK_HEIGHT, SYSTEM_TINY_GAP)

private fun systemThreeBlockMinHeight(block: Dp, gap: Dp): Dp =
    (block * SYSTEM_THREE_BLOCKS + gap * (SYSTEM_THREE_BLOCKS - 1)) * (1f / (1f - ACCESSORY_INSET_FRACTION * 2f))

/** Wallpapers tile: the next suggested picture after this delay. Never faster than once a minute. */
internal const val WALLPAPER_ROTATE_MS = 60_000L

/**
 * Height of the bottom label band: the label line (13 sp) plus its 4 dp vertical padding. Content of a tile
 * stays above it, so nothing overlaps the corner label.
 */
internal val TILE_LABEL_BAND: Dp = 17.dp

/** Gap between an icon (or the content above it) and the label band. */
internal val ICON_LABEL_GAP: Dp = 2.dp

/** Gap between a system tile's name and the value on its right (percentage or GB). */
internal val SYSTEM_NAME_VALUE_GAP: Dp = 6.dp

/** Flat translucent dark strip behind the wallpapers label only, so it reads over any picture. No gradient. */
internal val WALLPAPER_LABEL_STRIP: Color = Color.Black.copy(alpha = 0.7f)

/**
 * Right-edge animation: a tile cut by the grid's right edge is hidden (user, 2026-12-18). A hidden tile appears
 * when this share of its width is inside, and a shown one disappears below the second, lower share. The first is
 * under 1 for pixel rounding; the gap between them keeps a tile from flickering.
 */
internal const val TILE_EDGE_SHOW_FRACTION = 0.95f
internal const val TILE_EDGE_HIDE_FRACTION = 0.9f

/** Right-edge animation: scale of a hidden tile. It grows to full size about its center while it fades in. */
internal const val TILE_EDGE_HIDDEN_SCALE = 0.85f

/** Right-edge animation: time to appear or disappear, ease-out. Must stay ≤ 200 ms (AGENTS.md §4 motion rules). */
internal const val TILE_EDGE_DURATION_MS = 200
internal val TILE_EDGE_EASING: Easing = LinearOutSlowInEasing

/** "Mover": time for tiles to slide to their new places. Must stay ≤ 200 ms (AGENTS.md §4 motion rules). */
internal const val TILE_MOVE_DURATION_MS = 180

/** Extra time a tile that changed size is held fully shown after its resize motion, before the edge rule applies. */
internal const val TILE_RESIZE_HOLD_MARGIN_MS = 120

/** "Mover": ease-out, no bounce. */
internal val TILE_MOVE_EASING: Easing = LinearOutSlowInEasing

/** Draw order of the tile picked up in move mode, above the tiles it passes. Everything else is at rest. */
internal const val TILE_MOVING_Z_INDEX = 1f
internal const val TILE_REST_Z_INDEX = 0f

/** A displaced tile looks for the nearest free place: one row away costs as much as this many columns (R68). */
internal const val ROW_MOVE_COST = 2

/** Weight of the cost over the rows moved when scores are compared. Larger than any number of rows. */
internal const val SETTLE_ROW_BASE = 64

/**
 * Entrance of the home screen, once per process (R67). A tile fades in and slides from the right; each column starts a
 * little after the one before it, each section a little later still, up to a maximum delay. The whole sequence is
 * [ENTRANCE_TOTAL_MS], below 600 ms. Ease-out, no bounce.
 */
internal const val ENTRANCE_TILE_MS = 220
internal const val ENTRANCE_COLUMN_STEP_MS = 35
internal const val ENTRANCE_SECTION_STEP_MS = 40
internal const val ENTRANCE_MAX_DELAY_MS = 360
internal const val ENTRANCE_TOTAL_MS = ENTRANCE_MAX_DELAY_MS + ENTRANCE_TILE_MS
internal val ENTRANCE_SLIDE: Dp = 32.dp
internal val ENTRANCE_EASING: Easing = LinearOutSlowInEasing

/**
 * Scroll of the grid to a tile or section: one ease-out movement (user, 2026-12-19, R72). Must stay ≤ 200 ms (AGENTS.md §4
 * motion rules).
 */
internal const val GRID_SCROLL_DURATION_MS = 200
internal val GRID_SCROLL_EASING: Easing = LinearOutSlowInEasing

/** Frames to wait before following a focus that no key press of the grid caused: a focus restore may replace it. */
internal const val SCROLL_FOCUS_SETTLE_FRAMES = 4

/** Longest wait for a tile that is being scrolled into view, before it is asked to take focus anyway. */
internal const val SCROLL_SHOW_TIMEOUT_MS = 400L

/**
 * Reorder by touch (user, 2026-12-19, R76), only in move mode. A finger still for [DRAG_HOLD_MS] lifts the tile; a quicker
 * movement scrolls. With the finger this close to the left or right edge the grid scrolls at [DRAG_SCROLL_SPEED] per second.
 */
internal const val DRAG_HOLD_MS = 200L
internal val DRAG_EDGE_ZONE: Dp = 56.dp
internal val DRAG_SCROLL_SPEED: Dp = 480.dp

/** Longest time that one slow frame counts for in that scroll, so it does not jump. */
internal const val DRAG_SCROLL_MAX_FRAME_SECONDS = 0.05f

/** A dragged tile keeps its cell until it is this share of a cell away from it. Over one half, so it does not flicker. */
internal const val DRAG_KEEP_FRACTION = 0.6f

/** Longest wait for the dropped layout to be published. After it the grid shows what is stored. */
internal const val DRAG_PUBLISH_TIMEOUT_MS = 500L

/** Columns of a packing band when the section has no wider tile. */
internal const val MIN_BAND_COLUMNS = 2

/** "Mover": free cells shown as available slots, a flat translucent square with a thin outline (user, 2026-12-18). */
internal val MOVE_SLOT_FILL: Color = Color.White.copy(alpha = 0.08f)
internal val MOVE_SLOT_OUTLINE: Color = Color.White.copy(alpha = 0.25f)
internal val MOVE_SLOT_OUTLINE_WIDTH: Dp = 1.dp

// Optional built-in blocks (AGENTS.md §7 Q20, R38). Colors are placeholders until §7 Q5.
internal val NETWORK_TILE_BACKGROUND: Color = AccentGreen
internal val SIMPLE_CLOCK_BACKGROUND: Color = AccentPurple
internal val CALENDAR_TILE_BACKGROUND: Color = AccentRed
internal val RECENT_APPS_BACKGROUND: Color = FOLDER_BACKGROUND

/** Calendar tile: two rows high, like the 2x2 clock. */
internal const val CALENDAR_ROW_SPAN = CLOCK_SQUARE_ROW_SPAN

/** Recent apps tile: at most this many icons, in one row. */
internal const val RECENT_APPS_MAX_ICONS = 4

/** Inset of the optional blocks' content, as a fraction of the tile height. */
internal const val BLOCK_INSET_FRACTION = 0.08f

/** Network tile: icon box as a fraction of the space above the label band, and its text sizes as fractions of the tile height. */
internal const val NETWORK_ICON_FRACTION = 0.8f
internal const val NETWORK_TYPE_TEXT_FRACTION = 0.17f
internal const val NETWORK_INTERNET_TEXT_FRACTION = 0.13f
internal const val NETWORK_TEXT_GAP_FRACTION = 0.1f
internal const val NETWORK_GLYPH_STROKE_FRACTION = 0.09f

/** Simple clock tile: time and date sizes as fractions of the tile height, and the smallest scale when they do not fit. */
internal const val SIMPLE_CLOCK_TIME_FRACTION = 0.42f
internal const val SIMPLE_CLOCK_DATE_FRACTION = 0.15f
internal const val SIMPLE_CLOCK_GAP_FRACTION = 0.04f
internal const val SIMPLE_CLOCK_MIN_SCALE = 0.4f

/** Calendar tile: a weekday row plus up to six week rows, so a 6-week month always fits. */
internal const val CALENDAR_LINES = 7
internal const val CALENDAR_TEXT_FRACTION = 0.55f
internal const val CALENDAR_TODAY_INSET_FRACTION = 0.06f
internal const val CALENDAR_HEADER_ALPHA = 0.7f
internal const val CALENDAR_TODAY_TEXT_ALPHA = 1f

/** Recent apps tile: gap between icons, as a fraction of the tile height, and the empty-state text size. */
internal const val RECENT_GAP_FRACTION = 0.08f
internal const val RECENT_EMPTY_TEXT_FRACTION = 0.16f
internal const val RECENT_EMPTY_MAX_LINES = 2

// Portrait grid for phones (user, 2026-12-20, R85). Same gutter, gap between sections and title band as landscape.

/** Space left and right of the portrait grid. */
internal val PORTRAIT_SIDE_MARGIN: Dp = 16.dp

/** Widest the portrait grid gets, margins included: on wider phones it stays this wide, centered. */
internal val PORTRAIT_MAX_WIDTH: Dp = 520.dp

/** Space above the first section and below the last one, before the navigation bar inset. */
internal val PORTRAIT_VERTICAL_PADDING: Dp = 12.dp
