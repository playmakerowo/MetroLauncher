package com.example.launchermetro.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.example.launchermetro.R
import com.example.launchermetro.data.AppLanguage
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import java.text.Collator
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.layout.onPlaced
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.example.launchermetro.data.AppItem
import com.example.launchermetro.data.CLOCK_CELLS_SMALL
import com.example.launchermetro.data.CORNER_RADIUS_DP_STEP
import com.example.launchermetro.data.CalendarEntry
import com.example.launchermetro.data.ClockEntry
import com.example.launchermetro.data.NAVIGATION_SOUND_COUNT
import com.example.launchermetro.data.NetworkEntry
import com.example.launchermetro.data.RecentAppsEntry
import com.example.launchermetro.data.SimpleClockEntry
import com.example.launchermetro.data.SystemEntry
import com.example.launchermetro.data.WEEK_CELLS_SMALL
import com.example.launchermetro.data.WallpapersEntry
import com.example.launchermetro.data.WeeklyWeatherEntry
import com.example.launchermetro.ui.theme.BackgroundOptions
import com.example.launchermetro.ui.theme.SuggestedWallpaper
import com.example.launchermetro.ui.theme.suggestedWallpaper
import androidx.compose.ui.graphics.ImageBitmap
import com.example.launchermetro.ui.theme.backgroundBrushFor
import com.example.launchermetro.ui.tiles.FOLDER_APPS_DEFAULT_ROWS
import com.example.launchermetro.ui.tiles.FOLDER_APPS_WIDTH
import com.example.launchermetro.ui.tiles.folderAppsHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.platform.LocalContext
import com.example.launchermetro.ui.tiles.FolderAppsGrid
import kotlinx.coroutines.flow.StateFlow

/**
 * Panels over the root screen. [None] means no panel. [SideMenu] and [Wallpaper] are dropdowns under
 * the settings gear; [TileOptions] is a dropdown under the tile. [City] is the clock's city picker.
 */
enum class LauncherPanel {
    None, TileOptions, Folder, SideMenu, Wallpaper, AppList, SizeList, City,
    /** Settings "Animaciones": one switch per animation. */
    Animations,
    /** Settings "Sonidos": mute, volume and the choice of sound. */
    Sounds,
    /** App search, from the magnifier in the top bar (centered panel). */
    Search,
    /** Section picker inside the tile dropdown. */
    TileSections,
    /** Settings "Secciones". */
    SectionList,
    /** Actions of one section, from [SectionList]. */
    SectionActions,
    /** Delete confirmation, from [SectionActions]. */
    ConfirmDelete,
    /** Name input for a new or renamed section or folder (centered panel). */
    NameInput,
    /** Folder picker inside an app's tile dropdown. */
    TileFolders,
    /** Delete confirmation inside a folder's tile dropdown. */
    ConfirmDeleteFolder,
    /** Dropdown for an app long-pressed inside the open folder, which stays open under it. */
    FolderAppOptions,
    /** Settings "Bloques": which built-in blocks are on the home screen. */
    Blocks,
    /** Move mode: the "Add widget" dropdown of an empty slot. */
    SlotWidgets,
    /** Settings "Idioma": the launcher's own language. */
    Language,
    /** The recent apps block opened: a folder-like panel without rename, delete or remove. */
    RecentApps,
    /** First-setup / default-home help, anchored to the bell icon. */
    Setup,
    /** Disclosure before the accessibility settings open for the HOME-button service; BACK returns to [Setup]. */
    HomeKeyConsent,
    /** Active VPN apps / settings, anchored to the VPN icon. */
    Vpn,
    /** Settings "Barra superior": one switch per optional top-bar icon. */
    TopBar,
}

/**
 * Dropdown for a long-pressed tile, anchored to it by the caller: the name as header, then [openLabel]
 * ("Abrir", or "Cambiar ciudad" for the clock), "Mover", and for apps only "Aumentar tamaño" /
 * "Reducir tamaño" ([wide] is null for folders and the clock; the clock and weekly forecast have their own) and "Desinstalar" ([canUninstall]). BACK and tap-outside
 * close it in the caller. [canMove] is false only for empty folders, which have no saved position.
 * [onFolder] ("Carpeta…") is set only for apps; [onRename] and [onDeleteFolder] only for folders.
 */
@Composable
fun TileOptionsPanel(
    title: String,
    openLabel: String,
    canMove: Boolean,
    wide: Boolean?,
    canUninstall: Boolean,
    onOpen: () -> Unit,
    onMove: () -> Unit,
    onToggleSize: () -> Unit,
    onUninstall: () -> Unit,
    sectionName: String?,
    onSection: () -> Unit,
    canRemove: Boolean = false,
    onRemove: () -> Unit = {},
    /** The clock's size in cells (2 or 4), or null for other tiles. */
    clockCells: Int? = null,
    onToggleClockSize: () -> Unit = {},
    /** The weekly forecast's width in cells (2 or 3), or null for other tiles. */
    weekCells: Int? = null,
    onToggleWeekSize: () -> Unit = {},
    onFolder: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onDeleteFolder: (() -> Unit)? = null,
    /** False for blocks with no action of their own (simple clock, calendar): no "Abrir" row. */
    canOpen: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_DROPDOWN_WIDTH)) {
        OverlayTitle(title)
        if (canOpen) {
            OverlayIconRow(icon = { OpenGlyph() }, label = openLabel, onClick = onOpen, focusRequester = first)
        }
        if (canMove) {
            OverlayIconRow(
                icon = { MoveGlyph() },
                label = stringResource(R.string.tile_move),
                onClick = onMove,
                focusRequester = if (canOpen) null else first,
            )
        }
        // Each size row names the action and its glyph is the shape the tile has AFTER it.
        if (wide != null) {
            OverlayIconRow(
                icon = { SizeGlyph(if (wide) SIZE_GLYPH_SQUARE else SIZE_GLYPH_WIDE) },
                label = if (wide) stringResource(R.string.tile_shrink) else stringResource(R.string.tile_grow),
                onClick = onToggleSize,
            )
        }
        if (clockCells != null) {
            // 2 cells (2x1) grows to 2x2 (square); 4 cells (2x2) shrinks to 2x1 (rectangle).
            val grows = clockCells == CLOCK_CELLS_SMALL
            OverlayIconRow(
                icon = { SizeGlyph(if (grows) SIZE_GLYPH_SQUARE else SIZE_GLYPH_WIDE) },
                label = if (grows) stringResource(R.string.tile_grow) else stringResource(R.string.tile_shrink),
                onClick = onToggleClockSize,
            )
        }
        if (weekCells != null) {
            // 2 cells grows to 3x1 (wide bar); 3 cells shrinks to 2x1.
            val grows = weekCells == WEEK_CELLS_SMALL
            OverlayIconRow(
                icon = { SizeGlyph(if (grows) SIZE_GLYPH_WIDEST else SIZE_GLYPH_WIDE) },
                label = if (grows) stringResource(R.string.tile_grow) else stringResource(R.string.tile_shrink),
                onClick = onToggleWeekSize,
            )
        }
        // Opens the section picker in this same dropdown. [sectionName] is the current section.
        if (sectionName != null) {
            OverlayIconRow(icon = { SectionGlyph() }, label = stringResource(R.string.tile_section_row, sectionName), onClick = onSection)
        }
        // Opens the folder picker in this same dropdown.
        if (onFolder != null) {
            OverlayIconRow(icon = { FolderGlyph() }, label = stringResource(R.string.tile_folder), onClick = onFolder)
        }
        if (onRename != null) {
            OverlayIconRow(icon = { RenameGlyph() }, label = stringResource(R.string.action_rename), onClick = onRename)
        }
        if (onDeleteFolder != null) {
            OverlayIconRow(icon = { UninstallGlyph() }, label = stringResource(R.string.folder_delete), onClick = onDeleteFolder)
        }
        // Built-in tiles only: hides the tile from the home screen (it stays in "Todas las apps").
        if (canRemove) {
            OverlayIconRow(icon = { RemoveGlyph() }, label = stringResource(R.string.tile_remove_from_home), onClick = onRemove)
        }
        if (canUninstall) {
            OverlayIconRow(icon = { UninstallGlyph() }, label = stringResource(R.string.tile_uninstall), onClick = onUninstall)
        }
    }
}

/** Focusable row with a glyph on the left. Same focus style as [OverlayRow]. */
@Composable
internal fun OverlayIconRow(
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
    multiline: Boolean = false,
) {
    OverlayItem(
        onClick = onClick,
        modifier = if (multiline) modifier.fillMaxWidth().heightIn(min = OVERLAY_ROW_HEIGHT) else modifier.fillMaxWidth().height(OVERLAY_ROW_HEIGHT),
        focusRequester = focusRequester,
    ) {
        Row(
            modifier = if (multiline) {
                Modifier.padding(horizontal = OVERLAY_ROW_PADDING, vertical = OVERLAY_PANEL_SPACING)
            } else {
                Modifier.padding(horizontal = OVERLAY_ROW_PADDING)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Spacer(Modifier.width(OVERLAY_ROW_PADDING))
            OverlayText(label, maxLines = if (multiline) Int.MAX_VALUE else 1)
        }
    }
}

/**
 * Settings dropdown under the gear. Rows: "Columnas" (− / + within the caller's range), "Fondo"
 * (opens [WallpaperPanel]), "Bordes" (− / +, corner radius of the home tiles), "Animaciones" (opens [AnimationsPanel]), "Reordenar", "Lista de apps",
 * "Tamaño de apps", "Secciones", "Bloques" (opens [BlocksPanel]), "Barra superior" (opens [TopBarPanel]) and
 * "Idioma" (opens [LanguagePanel]). The caller anchors it and closes or switches panels.
 */
@Composable
fun SideMenuPanel(
    cellsPerColumn: Int,
    onCellsPerColumnChange: (Int) -> Unit,
    cornerRadiusDp: Int,
    onCornerRadiusChange: (Int) -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenAnimations: () -> Unit,
    onReorder: () -> Unit,
    onOpenAppList: () -> Unit,
    onOpenSizeList: () -> Unit,
    onOpenSections: () -> Unit,
    onOpenBlocks: () -> Unit,
    onOpenTopBar: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenDeviceSettings: () -> Unit,
    onOpenSounds: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    val columnsFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_SIDE_MENU_WIDTH)) {
        OverlayRow(stringResource(R.string.menu_device_settings), onOpenDeviceSettings, focusRequester = first)
        ColumnsRow(cellsPerColumn, onCellsPerColumnChange, columnsFocus)
        OverlayRow(stringResource(R.string.settings_wallpaper), onOpenWallpaper)
        CornersRow(cornerRadiusDp, onCornerRadiusChange)
        OverlayRow(stringResource(R.string.settings_animations), onOpenAnimations)
        OverlayRow(stringResource(R.string.settings_sounds), onOpenSounds)
        OverlayRow(stringResource(R.string.settings_reorder), onReorder)
        OverlayRow(stringResource(R.string.settings_app_list), onOpenAppList)
        OverlayRow(stringResource(R.string.settings_app_sizes), onOpenSizeList)
        OverlayRow(stringResource(R.string.settings_sections), onOpenSections)
        OverlayRow(stringResource(R.string.settings_blocks), onOpenBlocks)
        OverlayRow(stringResource(R.string.settings_top_bar), onOpenTopBar)
        OverlayRow(stringResource(R.string.settings_language), onOpenLanguage)
    }
}

/**
 * "Bloques" dropdown under the gear: built-in blocks in two groups, "En el inicio" (OK removes the block, − glyph)
 * and "Agregar" (OK adds it, + glyph). A group with no blocks has no title. The panel stays open after a change.
 *
 * Every row is a keyed child of ONE list, so a row that changes group is moved, not disposed: the focused node
 * survives and focus stays on the toggled row, with no request that could race the layout. (Rows built in two
 * separate loops would be disposed and recreated, and focus would fall back to the panel's entry, the first row.)
 * Once the moved row is placed, it is scrolled into view and, if it somehow lost the focus, focused again.
 * "Volver" and BACK return to the settings dropdown in the caller. [hiddenWidgetsFlow] is collected here.
 */
@Composable
fun BlocksPanel(
    hiddenWidgetsFlow: StateFlow<Set<String>>,
    onToggleWidget: (key: String, hidden: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hidden by hiddenWidgetsFlow.collectAsState()
    val requesters = remember { ACCESSORY_ROWS.associate { it.key to FocusRequester() } }
    val visibility = remember { ACCESSORY_ROWS.associate { it.key to BringIntoViewRequester() } }
    val backFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    // The block just toggled. Plain holder, not state: read only when a row is placed.
    val follow = remember { FollowedBlock() }
    val entries = remember(hidden) { blockEntries(hidden) }
    val firstRow = entries.firstOrNull { it.row != null }?.row
    val entry = firstRow?.let { requesters.getValue(it.key) } ?: backFocus
    LaunchedEffect(Unit) {
        withFrameNanos { }
        entry.requestFocus()
    }
    OverlayPanel(entry = entry, modifier = modifier.width(OVERLAY_SIDE_MENU_WIDTH)) {
        OverlayTitle(stringResource(R.string.settings_blocks))
        entries.forEach { item ->
            key(item.id) {
                val row = item.row
                when {
                    row == null && item.title != null ->
                        OverlayText(stringResource(item.title), modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING))
                    row == null -> OverlayRow(stringResource(R.string.action_back), onBack, focusRequester = backFocus)
                    else -> OverlayIconRow(
                        icon = { if (item.shown) MinusGlyph() else PlusGlyph() },
                        label = stringResource(row.labelRes),
                        onClick = {
                            follow.key = row.key
                            onToggleWidget(row.key, item.shown)
                        },
                        focusRequester = requesters.getValue(row.key),
                        modifier = Modifier
                            .bringIntoViewRequester(visibility.getValue(row.key))
                            .onPlaced {
                                if (follow.key == row.key) {
                                    follow.key = null
                                    runCatching { requesters.getValue(row.key).requestFocus() }
                                    scope.launch { visibility.getValue(row.key).bringIntoView() }
                                }
                            },
                    )
                }
            }
        }
    }
}

/** The key of the block whose row was just toggled, until that row is placed in its new group. */
private class FollowedBlock {
    var key: String? = null
}

/** One child of [BlocksPanel]: a group title, a block row ([row] set, [shown] = it is on the home screen) or "Volver". */
private class BlockEntry(val id: String, @StringRes val title: Int? = null, val row: AccessoryRow? = null, val shown: Boolean = false)

/** Titles and rows in display order. A group with no rows has no title. */
private fun blockEntries(hidden: Set<String>): List<BlockEntry> {
    val shown = ACCESSORY_ROWS.filter { it.key !in hidden }
    val available = ACCESSORY_ROWS.filter { it.key in hidden }
    return buildList {
        if (shown.isNotEmpty()) add(BlockEntry(id = "title:shown", title = R.string.settings_blocks_on_home))
        shown.forEach { add(BlockEntry(id = it.key, row = it, shown = true)) }
        if (available.isNotEmpty()) add(BlockEntry(id = "title:available", title = R.string.settings_blocks_add))
        available.forEach { add(BlockEntry(id = it.key, row = it, shown = false)) }
        add(BlockEntry(id = "back"))
    }
}

/**
 * "Animaciones" dropdown under the gear: one switch per animation. OK flips a switch; the panel stays open
 * and the row keeps focus. "Volver" and BACK return to the settings dropdown in the caller.
 */
@Composable
fun AnimationsPanel(
    entranceAnimation: Boolean,
    tileAnimations: Boolean,
    moveAnimations: Boolean,
    menuAnimations: Boolean,
    onToggleEntrance: () -> Unit,
    onToggleTile: () -> Unit,
    onToggleMove: () -> Unit,
    onToggleMenu: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_SIDE_MENU_WIDTH)) {
        OverlayTitle(stringResource(R.string.settings_animations))
        OverlayRow(label = switchLabel(R.string.anim_entrance, entranceAnimation), onClick = onToggleEntrance, focusRequester = first)
        OverlayRow(label = switchLabel(R.string.anim_far_tiles, tileAnimations), onClick = onToggleTile)
        OverlayRow(label = switchLabel(R.string.anim_move_apps, moveAnimations), onClick = onToggleMove)
        OverlayRow(label = switchLabel(R.string.anim_menus, menuAnimations), onClick = onToggleMenu)
        OverlayRow(stringResource(R.string.action_back), onBack)
    }
}

/**
 * "Sonidos" dropdown under the gear: the mute switch, the volume (− and +), and the four sounds, the chosen one with a
 * check mark. Every row keeps focus when used and the panel stays open; the caller plays the samples. "Volver" and
 * BACK return to the settings dropdown in the caller.
 */
@Composable
fun SoundsPanel(
    soundOn: Boolean,
    volumePercent: Int,
    choice: Int,
    onToggleSound: () -> Unit,
    onVolumeStep: (direction: Int) -> Unit,
    onChoose: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_SIDE_MENU_WIDTH)) {
        OverlayTitle(stringResource(R.string.settings_sounds))
        OverlayRow(label = switchLabel(R.string.settings_navigation_sound, soundOn), onClick = onToggleSound, focusRequester = first)
        Row(
            modifier = Modifier.fillMaxWidth().height(OVERLAY_ROW_HEIGHT),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OverlayText(
                stringResource(R.string.sounds_volume, volumePercent),
                modifier = Modifier.weight(1f).padding(horizontal = OVERLAY_ROW_PADDING),
            )
            OverlayItem(
                onClick = { onVolumeStep(-1) },
                modifier = Modifier.size(OVERLAY_BUTTON_SIZE),
                contentAlignment = Alignment.Center,
            ) {
                OverlayText("−", modifier = Modifier.align(Alignment.Center))
            }
            OverlayItem(
                onClick = { onVolumeStep(1) },
                modifier = Modifier.size(OVERLAY_BUTTON_SIZE),
                contentAlignment = Alignment.Center,
            ) {
                OverlayText("+", modifier = Modifier.align(Alignment.Center))
            }
        }
        for (option in 1..NAVIGATION_SOUND_COUNT) {
            OverlayIconRow(
                icon = { LanguageMark(option == choice) },
                label = stringResource(R.string.sounds_option, option),
                onClick = { onChoose(option) },
            )
        }
        OverlayRow(stringResource(R.string.action_back), onBack)
    }
}

/**
 * "Barra superior" dropdown under the gear: one switch per optional icon. The gear can never be hidden, so it has no
 * row. OK flips a switch; the bar changes behind the menu at once and the row keeps focus. "Volver" and BACK return to
 * the settings dropdown in the caller.
 */
@Composable
fun TopBarPanel(
    showUserIcon: Boolean,
    showNetworkIcon: Boolean,
    showSetupIcon: Boolean,
    showVpnIcon: Boolean,
    showReorderIcon: Boolean,
    showSearchIcon: Boolean,
    onToggleUser: () -> Unit,
    onToggleNetwork: () -> Unit,
    onToggleSetup: () -> Unit,
    onToggleVpn: () -> Unit,
    onToggleReorder: () -> Unit,
    onToggleSearch: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_SIDE_MENU_WIDTH)) {
        OverlayTitle(stringResource(R.string.settings_top_bar))
        OverlayRow(label = switchLabel(R.string.bar_icon_user, showUserIcon), onClick = onToggleUser, focusRequester = first)
        OverlayRow(label = switchLabel(R.string.block_network, showNetworkIcon), onClick = onToggleNetwork)
        OverlayRow(label = switchLabel(R.string.bar_icon_setup, showSetupIcon), onClick = onToggleSetup)
        OverlayRow(label = switchLabel(R.string.bar_icon_vpn, showVpnIcon), onClick = onToggleVpn)
        OverlayRow(label = switchLabel(R.string.settings_reorder, showReorderIcon), onClick = onToggleReorder)
        OverlayRow(label = switchLabel(R.string.bar_icon_search, showSearchIcon), onClick = onToggleSearch)
        OverlayRow(stringResource(R.string.action_back), onBack)
    }
}

@Composable
private fun switchLabel(@StringRes name: Int, on: Boolean): String =
    stringResource(if (on) R.string.switch_on else R.string.switch_off, stringResource(name))

/**
 * "Idioma" dropdown under the gear: "Automático" (follows the system), every language by its own name, then
 * "Idioma del sistema" (the system's language settings) and "Volver". The current choice has a check mark and the
 * first focus ([current] is a tag from the options, or null for automatic); the panel scrolls to it. The caller
 * applies the choice, which may recreate the activity. BACK returns to the settings dropdown in the caller.
 */
@Composable
fun LanguagePanel(
    current: String?,
    onSelect: (tag: String?) -> Unit,
    onOpenSystemSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { currentFocus.requestFocus() }
    OverlayPanel(entry = currentFocus, modifier = modifier.width(OVERLAY_SIDE_MENU_WIDTH)) {
        OverlayTitle(stringResource(R.string.settings_language))
        OverlayIconRow(
            icon = { LanguageMark(current == null) },
            label = stringResource(R.string.language_auto),
            onClick = { onSelect(null) },
            focusRequester = if (current == null) currentFocus else null,
        )
        AppLanguage.OPTIONS.forEach { option ->
            val selected = option.tag == current
            OverlayIconRow(
                icon = { LanguageMark(selected) },
                label = option.nativeName,
                onClick = { onSelect(option.tag) },
                focusRequester = if (selected) currentFocus else null,
            )
        }
        OverlayRow(stringResource(R.string.language_system_settings), onOpenSystemSettings)
        OverlayRow(stringResource(R.string.action_back), onBack)
    }
}

/** A check mark for the chosen language, or an empty slot of the same width so the names stay aligned. */
@Composable
private fun LanguageMark(selected: Boolean) {
    if (selected) CheckGlyph() else Spacer(Modifier.size(OVERLAY_ICON_SIZE))
}

/**
 * Wallpaper dropdown under the gear, opened from "Fondo". Gradient swatches (picking one clears the
 * image), "Elegir de la galería", "Quitar imagen" (only when an image is set) and "Volver". BACK
 * returns to the settings dropdown in the caller.
 */
@Composable
fun WallpaperPanel(
    selectedIndex: Int,
    selectedSuggested: SuggestedWallpaper?,
    hasImage: Boolean,
    onSelectSwatch: (Int) -> Unit,
    onSelectSuggested: (SuggestedWallpaper) -> Unit,
    onChooseImage: () -> Unit,
    onClearImage: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    // Scrolls when the rows are taller than the screen (the panel is scrollable by default).
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_SIDE_MENU_WIDTH)) {
        BackgroundRow(selectedIndex, onSelectSwatch, firstFocus = first)
        SuggestedRow(selectedSuggested, onSelectSuggested)
        OverlayRow(stringResource(R.string.wallpaper_pick_gallery), onChooseImage)
        if (hasImage) OverlayRow(stringResource(R.string.wallpaper_remove_image), onClearImage)
        OverlayRow(stringResource(R.string.action_back), onBack)
    }
}

/**
 * Every app with its size. OK toggles the app between short (1 cell) and long (2 cells) through
 * [onToggleWide]; the row label shows the current size. "Volver" returns to the side menu.
 */
@Composable
fun SizeListPanel(
    apps: List<AppItem>,
    clockCells: Int,
    onToggleClock: () -> Unit,
    weekCells: Int,
    onToggleWeek: () -> Unit,
    onToggleWide: (packageName: String, wide: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    OverlayPanel(entry = first, modifier = modifier.width(OVERLAY_DIALOG_WIDTH), scrollable = false) {
        OverlayTitle(stringResource(R.string.settings_app_sizes))
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(OVERLAY_PANEL_SPACING),
        ) {
            // The clock is listed first, so a D-pad user can change it without the long-press menu.
            item {
                OverlayRow(
                    label = pluralStringResource(R.plurals.clock_size_cells, clockCells, clockCells),
                    onClick = onToggleClock,
                    focusRequester = first,
                )
            }
            item {
                OverlayRow(
                    label = pluralStringResource(R.plurals.weekly_size_cells, weekCells, weekCells),
                    onClick = onToggleWeek,
                    modifier = Modifier.separatorAbove(),
                )
            }
            itemsIndexed(apps, key = { _, app -> app.packageName }) { _, app ->
                OverlayRow(
                    label = stringResource(
                        R.string.app_size_row,
                        app.label,
                        stringResource(if (app.wide) R.string.size_long else R.string.size_short),
                    ),
                    onClick = { onToggleWide(app.packageName, !app.wide) },
                    modifier = Modifier.separatorAbove(),
                )
            }
            item {
                OverlayRow(label = stringResource(R.string.action_back), onClick = onBack, modifier = Modifier.separatorAbove())
            }
        }
    }
}

/**
 * Folder opened from its tile: a panel over the grid with the folder name top-left, a close "X"
 * top-right, and the apps as square cells. OK launches an app. The panel closes on "X", on BACK
 * (caller), or on a tap outside it. The scrim is not focusable, so it only takes taps.
 * [modifier] should fill the screen; the panel is centered inside it.
 *
 * [onAppLongClick] gets the app and its window bounds, to anchor a dropdown on it. While that dropdown is
 * open ([covered]) focus can leave this panel and cannot come back in. When it closes, focus goes to
 * [focusApp], or to the first app when that is null or not in the folder any more.
 */
@Composable
fun FolderPanel(
    name: String,
    apps: List<AppItem>,
    onLaunch: (packageName: String) -> Unit,
    onAppLongClick: (packageName: String, bounds: Rect) -> Unit,
    onClose: () -> Unit,
    focusApp: String?,
    covered: Boolean,
    modifier: Modifier = Modifier,
    /** Applied to the panel box itself (not the screen-wide catcher): the caller's open/close animation. */
    panelModifier: Modifier = Modifier,
) {
    // Closing animation: the same content, inert (see LocalPanelClosing). It must not take or request focus, and
    // clicks, taps and the tap catcher do nothing, so they reach the grid.
    val closing = LocalPanelClosing.current
    val closeRequester = remember { FocusRequester() }
    val entryApp = remember { FocusRequester() }
    val entry = if (apps.isEmpty()) closeRequester else entryApp
    // On opening, and each time the dropdown over it closes.
    LaunchedEffect(covered) {
        if (!covered && !closing) entry.requestFocus()
    }
    // Opening and closing are animated by the caller ([PanelTransition]).
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (closing) Modifier else Modifier.pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) }),
    ) {
        // Compact: sized by its content (the app grid), centered, translucent.
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .then(panelModifier)
                // The boundary refuses every exit, the dropdown's focus request included, so it is off meanwhile.
                .then(
                    when {
                        // The boundary refuses every exit, which would keep focus from leaving while it closes.
                        closing -> Modifier
                        covered -> Modifier.blockFocusEntry(blocked = true)
                        else -> Modifier.panelFocusBoundary(entry)
                    },
                )
                .background(OVERLAY_FOLDER_PANEL_COLOR)
                .padding(FOLDER_PANEL_PADDING)
                // Taps on the panel itself must not reach the scrim and close it.
                .then(if (closing) Modifier else Modifier.pointerInput(Unit) { detectTapGestures(onTap = {}) }),
        ) {
            // A narrow window (portrait phone) scales the 4-wide content down to fit; wide windows are untouched.
            val windowWidthPx = LocalWindowInfo.current.containerSize.width
            val marginPx = with(LocalDensity.current) { (FOLDER_PANEL_PADDING + FOLDER_PANEL_SCREEN_MARGIN).roundToPx() * 2 }
            // Phones show 3 rows when padding, header and 3 rows fit between the system bars (centered panel: twice
            // the larger bar); a phone in landscape keeps 2. The TV check is read once.
            val context = LocalContext.current
            val tv = remember(context) { isAndroidTv(context) }
            val density = LocalDensity.current
            val windowHeightPx = LocalWindowInfo.current.containerSize.height
            val insets = WindowInsets.safeDrawing
            val barPx = maxOf(insets.getTop(density), insets.getBottom(density))
            val maxRows = if (tv) {
                FOLDER_APPS_DEFAULT_ROWS
            } else {
                val needed = FOLDER_PANEL_PADDING * 2 + OVERLAY_BUTTON_SIZE + OVERLAY_PANEL_SPACING +
                    folderAppsHeight(FOLDER_PHONE_ROWS) + FOLDER_PANEL_SCREEN_MARGIN * 2
                if (with(density) { needed.roundToPx() } <= windowHeightPx - 2 * barPx) FOLDER_PHONE_ROWS else FOLDER_APPS_DEFAULT_ROWS
            }
            Column(
                modifier = Modifier.shrinkToWidth(windowWidthPx - marginPx),
                verticalArrangement = Arrangement.spacedBy(OVERLAY_PANEL_SPACING),
            ) {
                // Exactly the width of the app grid: the panel wraps the grid, and the title row is fixed to
                // the same width, so the X sits at the panel's right edge.
                Row(
                    modifier = Modifier.width(FOLDER_APPS_WIDTH),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OverlayTitle(name, modifier = Modifier.weight(1f))
                    OverlayItem(
                        onClick = { if (!closing) onClose() },
                        modifier = Modifier.size(OVERLAY_BUTTON_SIZE),
                        focusRequester = closeRequester,
                        contentAlignment = Alignment.Center,
                    ) {
                        OverlayText(stringResource(R.string.close_glyph), modifier = Modifier.align(Alignment.Center))
                    }
                }
                // Sized by the grid itself: 4 cells wide, 1-2 rows visible, scrolls beyond 8 apps.
                FolderAppsGrid(
                    apps = apps,
                    onAppClick = { packageName -> if (!closing) onLaunch(packageName) },
                    onAppLongClick = { packageName, bounds -> if (!closing) onAppLongClick(packageName, bounds) },
                    firstItemFocus = entryApp,
                    focusPackage = focusApp,
                    // UP from the top row goes to the close button; DOWN from the close button returns to the grid.
                    upFocus = closeRequester,
                    maxRows = maxRows,
                )
            }
        }
    }
}

/**
 * "Todas las apps", the one app list for both "Más apps" and settings. Anchored by the caller to the
 * side of the screen, with no scrim. Sorted by label once per list (locale-aware), so toggling never
 * reorders it. Each row has two targets: the name (OK opens the app, hidden ones too) and a checkbox
 * (checked = shown on the home screen; OK toggles it at once and the panel stays open). LEFT/RIGHT move
 * between them; UP/DOWN keep the column. [checkboxFirst] puts the initial focus on the first row's
 * checkbox (opened from "Más apps"), otherwise on its name (opened from settings). "Volver" closes it
 * through [onBack].
 */
@Composable
fun AppListPanel(
    appsFlow: StateFlow<List<AppItem>>,
    hiddenFlow: StateFlow<Set<String>>,
    hiddenWidgetsFlow: StateFlow<Set<String>>,
    checkboxFirst: Boolean,
    onLaunch: (packageName: String) -> Unit,
    onToggleHidden: (packageName: String, hidden: Boolean) -> Unit,
    onOpenAccessory: (key: String) -> Unit,
    onToggleWidget: (key: String, hidden: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val apps by appsFlow.collectAsState()
    val hidden by hiddenFlow.collectAsState()
    val hiddenWidgets by hiddenWidgetsFlow.collectAsState()
    val locale = LocalConfiguration.current.locales[0]
    val collator = remember(locale) { Collator.getInstance(locale) }
    val sorted = remember(apps, collator) { apps.sortedWith { a, b -> collator.compare(a.label, b.label) } }
    val firstName = remember { FocusRequester() }
    val firstCheck = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    // The accessory group is never empty, so the first row is always an accessory or an app.
    val initial = if (checkboxFirst) firstCheck else firstName
    // After the first frame: the lazy rows that hold the requesters are composed during layout, so a request
    // made right after composition can miss them.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        initial.requestFocus()
    }
    val listState = rememberLazyListState()
    OverlayPanel(
        entry = initial,
        modifier = modifier.width(OVERLAY_DIALOG_WIDTH),
        scrollable = false,
        onKeyboardReturn = { listState.scrollToItem(0) },
    ) {
        OverlayTitle(stringResource(R.string.all_apps_title))
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(OVERLAY_PANEL_SPACING),
        ) {
            // Built-in tiles first. The name runs the tile's own click; the checkbox hides it from the home screen.
            item(key = "header:accessories") { OverlayText(stringResource(R.string.accessories_header), modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING)) }
            itemsIndexed(ACCESSORY_ROWS, key = { _, row -> row.key }) { index, row ->
                val shown = row.key !in hiddenWidgets
                AppToggleRow(
                    label = stringResource(row.labelRes),
                    icon = null,
                    shown = shown,
                    onOpen = { onOpenAccessory(row.key) },
                    onToggle = { onToggleWidget(row.key, shown) },
                    nameFocus = if (index == 0) firstName else null,
                    checkFocus = if (index == 0) firstCheck else null,
                )
            }
            itemsIndexed(sorted, key = { _, app -> app.packageName }) { _, app ->
                val shown = app.packageName !in hidden
                AppToggleRow(
                    label = app.label,
                    icon = app.icon,
                    shown = shown,
                    onOpen = { onLaunch(app.packageName) },
                    // Checked (shown) becomes hidden on OK, and the reverse.
                    onToggle = { onToggleHidden(app.packageName, shown) },
                    nameFocus = null,
                    checkFocus = null,
                )
            }
            item {
                OverlayRow(
                    label = stringResource(R.string.action_back),
                    onClick = onBack,
                    focusRequester = closeFocus,
                    modifier = Modifier.separatorAbove(),
                )
            }
        }
    }
}

/** A built-in tile in [AppListPanel]: its key and the label shown there. */
internal class AccessoryRow(val key: String, @StringRes val labelRes: Int)

internal val ACCESSORY_ROWS = listOf(
    AccessoryRow(ClockEntry.key, R.string.block_clock_weather),
    AccessoryRow(WeeklyWeatherEntry.key, R.string.block_weekly_weather),
    AccessoryRow(SystemEntry.key, R.string.block_system),
    AccessoryRow(WallpapersEntry.key, R.string.block_wallpapers),
    AccessoryRow(NetworkEntry.key, R.string.block_network),
    AccessoryRow(SimpleClockEntry.key, R.string.block_simple_clock),
    AccessoryRow(CalendarEntry.key, R.string.block_calendar),
    AccessoryRow(RecentAppsEntry.key, R.string.block_recent_apps),
)

/** One row in [AppListPanel]: name target on the left, checkbox target on the right. [icon] is null for built-in tiles. */
@Composable
private fun AppToggleRow(
    label: String,
    icon: ImageBitmap?,
    shown: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    nameFocus: FocusRequester?,
    checkFocus: FocusRequester?,
) {
    Row(
        modifier = Modifier.separatorAbove().fillMaxWidth().height(OVERLAY_ROW_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OverlayItem(
            onClick = onOpen,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            focusRequester = nameFocus,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
                    icon?.let { bitmap ->
                        Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.width(OVERLAY_ROW_PADDING))
                OverlayText(label, modifier = Modifier.weight(1f))
            }
        }
        OverlayItem(
            onClick = onToggle,
            modifier = Modifier
                .size(OVERLAY_BUTTON_SIZE)
                .semantics {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(shown)
                    contentDescription = label
                },
            focusRequester = checkFocus,
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(OVERLAY_CHECKBOX_SIZE)
                    .border(OVERLAY_ICON_STROKE, OVERLAY_TEXT_COLOR, RectangleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (shown) {
                    Box(modifier = Modifier.size(OVERLAY_CHECK_MARK_SIZE).background(OVERLAY_TEXT_COLOR))
                }
            }
        }
    }
}


@Composable
private fun ColumnsRow(cells: Int, onChange: (Int) -> Unit, firstFocus: FocusRequester) {
    StepperRow(
        label = stringResource(R.string.settings_columns),
        value = cells.toString(),
        onMinus = { onChange(cells - 1) },
        onPlus = { onChange(cells + 1) },
        minusFocus = firstFocus,
    )
}

/** Corner radius of the home tiles. The store keeps the value in range, so − and + do nothing at the ends. */
@Composable
private fun CornersRow(dp: Int, onChange: (Int) -> Unit) {
    StepperRow(
        label = stringResource(R.string.menu_corners),
        value = if (dp == 0) stringResource(R.string.corners_square) else stringResource(R.string.corners_value, dp),
        onMinus = { onChange(dp - CORNER_RADIUS_DP_STEP) },
        onPlus = { onChange(dp + CORNER_RADIUS_DP_STEP) },
        valueWidth = OVERLAY_WIDE_VALUE_WIDTH,
    )
}

/** A label, then − value +. [valueWidth] is fixed, so the focused button does not move when the text changes. */
@Composable
private fun StepperRow(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusFocus: FocusRequester? = null,
    valueWidth: Dp = OVERLAY_VALUE_WIDTH,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(OVERLAY_ROW_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OverlayText(label, modifier = Modifier.weight(1f).padding(start = OVERLAY_ROW_PADDING))
        OverlayItem(
            onClick = onMinus,
            modifier = Modifier.size(OVERLAY_BUTTON_SIZE),
            focusRequester = minusFocus,
            contentAlignment = Alignment.Center,
        ) {
            OverlayText("−", modifier = Modifier.align(Alignment.Center))
        }
        OverlayText(
            text = value,
            modifier = Modifier.width(valueWidth),
            textAlign = TextAlign.Center,
        )
        OverlayItem(
            onClick = onPlus,
            modifier = Modifier.size(OVERLAY_BUTTON_SIZE),
            contentAlignment = Alignment.Center,
        ) {
            OverlayText("+", modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** Six drawn wallpapers. The selected one has the same mark as the gradient swatches. */
@Composable
private fun SuggestedRow(selected: SuggestedWallpaper?, onSelect: (SuggestedWallpaper) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(OVERLAY_SWATCH_SPACING)) {
        OverlayText(stringResource(R.string.wallpaper_suggested), modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING))
        Row(horizontalArrangement = Arrangement.spacedBy(OVERLAY_SWATCH_SPACING)) {
            SuggestedWallpaper.entries.forEach { wallpaper ->
                OverlayItem(
                    onClick = { onSelect(wallpaper) },
                    modifier = Modifier.size(OVERLAY_SWATCH_SIZE),
                ) {
                    Box(modifier = Modifier.fillMaxSize().suggestedWallpaper(wallpaper)) {
                        if (wallpaper == selected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(OVERLAY_SELECTED_MARK_SIZE)
                                    .background(OVERLAY_FOCUS_BORDER),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackgroundRow(selected: Int, onSelect: (Int) -> Unit, firstFocus: FocusRequester? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(OVERLAY_SWATCH_SPACING)) {
        OverlayText(stringResource(R.string.settings_wallpaper), modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING))
        Row(horizontalArrangement = Arrangement.spacedBy(OVERLAY_SWATCH_SPACING)) {
            repeat(BackgroundOptions.size) { index ->
                OverlayItem(
                    onClick = { onSelect(index) },
                    modifier = Modifier.size(OVERLAY_SWATCH_SIZE),
                    focusRequester = if (index == 0) firstFocus else null,
                ) {
                    // Gradient swatch: the same brush as the root background.
                    Box(modifier = Modifier.fillMaxSize().background(backgroundBrushFor(index))) {
                        if (index == selected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(OVERLAY_SELECTED_MARK_SIZE)
                                    .background(OVERLAY_FOCUS_BORDER),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Focusable row. Focus is shown with a flat fill and a 2dp outline, no motion. Built on
 * [clickable], so D-pad CENTER and ENTER activate it.
 */
@Composable
internal fun OverlayItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    contentAlignment: Alignment = Alignment.CenterStart,
    content: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .navSoundOnFocus()
            .clickable(onClick = onClick)
            .background(if (focused) OVERLAY_FOCUS_FILL else Color.Transparent)
            .border(
                width = OVERLAY_FOCUS_BORDER_WIDTH,
                color = if (focused) OVERLAY_FOCUS_BORDER else Color.Transparent,
                shape = RectangleShape,
            ),
        contentAlignment = contentAlignment,
        content = content,
    )
}

@Composable
internal fun OverlayRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    OverlayItem(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(OVERLAY_ROW_HEIGHT),
        focusRequester = focusRequester,
    ) {
        OverlayText(label, modifier = Modifier.padding(horizontal = OVERLAY_ROW_PADDING))
    }
}

/**
 * Panel body. [scrollable] scrolls the rows when they are taller than the space available, and
 * focus scrolls them into view. Turn it off when a child uses weight (a LazyColumn), because weight
 * needs a bounded height. Plays the menu opening animation when it is on (see [rememberMenuEntrance]).
 */
@Composable
internal fun OverlayPanel(
    entry: FocusRequester,
    modifier: Modifier,
    scrollable: Boolean = true,
    color: Color = OVERLAY_PANEL_COLOR,
    padding: Dp = OVERLAY_PANEL_PADDING,
    onKeyboardReturn: suspend () -> Unit = {},
    entrance: Boolean = true,
    /** Thin lines between consecutive children and under the title; off for the tile grids (search). */
    separators: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tracker = remember { SeparatorTracker() }
    val arrangement = remember(tracker) { TrackingArrangement(tracker) }
    val scrollState = rememberScrollState()
    var hasFocus by remember { mutableStateOf(false) }
    val inputMode = LocalInputModeManager.current.inputMode
    // A touch can leave the panel with nothing focused (touch mode refuses the entry request). When a
    // keyboard key arrives and the panel has no focus, bring the view back to the top and focus the entry.
    // Focus already inside the panel is left alone.
    val closing = LocalPanelClosing.current
    LaunchedEffect(inputMode) {
        if (inputMode == InputMode.Keyboard && !hasFocus && !closing) {
            if (scrollable) scrollState.scrollTo(0)
            onKeyboardReturn()
            // A scrolled-away lazy row is composed again only after a frame; a request before that has no node.
            withFrameNanos { }
            entry.requestFocus()
        }
    }
    val entranceProgress = if (entrance) rememberMenuEntrance() else null
    Column(
        modifier = modifier
            .menuEntrance(entranceProgress)
            .then(if (closing) Modifier else Modifier.panelFocusBoundary(entry))
            .onFocusChanged { hasFocus = it.hasFocus }
            .background(color)
            // Before the padding and the scroll, so the bar keeps its place on the panel's right edge. The scroll
            // state is read only while drawing: scrolling redraws the bar and recomposes nothing.
            .then(if (scrollable) Modifier.drawWithContent {
                drawContent()
                val range = scrollState.maxValue
                if (range > 0) {
                    val width = OVERLAY_SCROLLBAR_WIDTH.toPx()
                    val left = size.width - width
                    drawRect(OVERLAY_SCROLLBAR_TRACK_COLOR, Offset(left, 0f), Size(width, size.height))
                    val thumb = (size.height * size.height / (size.height + range))
                        .coerceAtLeast(OVERLAY_SCROLLBAR_MIN_THUMB.toPx())
                        .coerceAtMost(size.height)
                    val top = (size.height - thumb) * scrollState.value / range
                    drawRect(OVERLAY_SCROLLBAR_THUMB_COLOR, Offset(left, top), Size(width, thumb))
                }
            } else Modifier)
            .padding(padding)
            .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
            // After the scroll, so the lines between rows move with them.
            .then(if (separators) Modifier.panelSeparators(tracker) else Modifier)
            // Taps on the panel must not reach the tap catcher behind it, which closes the dropdown.
            .pointerInput(Unit) { detectTapGestures(onTap = {}) },
        verticalArrangement = arrangement,
        content = content,
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun OverlayTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = OVERLAY_TEXT_COLOR,
        fontSize = OVERLAY_TITLE_SIZE,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun OverlayText(
    text: String,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
    fontSize: TextUnit = OVERLAY_TEXT_SIZE,
    maxLines: Int = 1,
) {
    Text(
        text = text,
        modifier = modifier,
        color = OVERLAY_TEXT_COLOR,
        fontSize = fontSize,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = if (maxLines == 1) TextOverflow.Ellipsis else TextOverflow.Clip,
    )
}
