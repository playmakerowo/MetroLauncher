package com.example.launchermetro.ui.tiles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.example.launchermetro.data.AppItem
import com.example.launchermetro.data.CLOCK_CELLS_LARGE
import com.example.launchermetro.data.CLOCK_CELLS_SMALL
import com.example.launchermetro.data.WEEK_CELLS_LARGE
import com.example.launchermetro.data.WEEK_CELLS_SMALL
import com.example.launchermetro.data.DEFAULT_CELLS_PER_COLUMN
import com.example.launchermetro.data.FolderEntry
import com.example.launchermetro.data.LauncherItem
import com.example.launchermetro.data.LauncherSection
import com.example.launchermetro.data.MAX_CELLS_PER_COLUMN
import com.example.launchermetro.data.MIN_CELLS_PER_COLUMN
import com.example.launchermetro.data.NetworkState
import com.example.launchermetro.data.WeatherInfo
import com.example.launchermetro.data.DailyForecast
import com.example.launchermetro.data.SystemStats
import com.example.launchermetro.data.TilePin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val GROUP_CONTENT_TYPE = "tileGroup"

/** Lazy cache window, ahead and behind the viewport, as a fraction of the viewport: half a viewport each way. */
private const val CACHE_WINDOW_VIEWPORTS = 0.5f

/** Default for [MetroTileGrid.focusedPackage]: no saved focus, so the first tile gets focus. */
private val NoFocusedPackage: () -> String? = { null }

/** Default for [MetroTileGrid.onLongPressSelect]: does nothing. */
private val NoLongPressSelect: (key: String, bounds: Rect) -> Unit = { _, _ -> }
private val NoBoundsClick: (bounds: Rect) -> Unit = {}
private val NoSlotSelect: (slot: SlotTarget, bounds: Rect) -> Unit = { _, _ -> }
private val NoSlotFocused: (slot: SlotTarget) -> Unit = {}
private val NoDragStart: (key: String) -> Unit = {}

/** Shared no-op for the click callbacks of the clock and "more apps" tiles. */
private val NoClick: () -> Unit = {}

/** Default for [MetroTileGrid.systemStats]: emits nothing. One shared instance keeps the parameter stable. */
private val NoSystemStats: Flow<SystemStats> = emptyFlow()

/**
 * Metro start-screen grid. Sections are laid out left to right in one row. Each section has its own
 * columns and subtitle, and its own tiles packed on their own. Cell size comes from the available height
 * at runtime, minus the subtitle band. Long tiles span two columns, folder tiles are always short, the
 * clock is long, and the "more apps" tile is short and last until the user moves it (then it is a pinned tile of the
 * section that holds it, and moves like any tile through [onLongPressSelect]).
 *
 * Layout: each lazy item is one column group of a section (see [SectionPacker]). A long tile sits in its
 * start column and covers that column, the gutter, and the next column. The next column is in the same
 * group, so the tile never leaves composition while it is still visible. The subtitle is the first thing
 * in its section's first group, so it scrolls with the section and is not focusable.
 *
 * Focus: on first load and when the sections change, focus moves to the tile for [movingPackage] or
 * [focusedPackage] (or to the first tile if it is missing). When [restoreFocusSignal] changes, focus is
 * restored the same way, even if that tile already has focus. If the saved tile is gone, focus goes to
 * the tile nearest to where the saved one was, in the global column order across sections. While
 * [focusEnabled] is false (for example, a panel is open above the grid), the grid never requests focus:
 * changes and signals are held until it is true again. [focusedPackage] is read only inside effects.
 * [onTileFocused] reports every tile that gains focus.
 *
 * LEFT and RIGHT go to the nearest tile in that direction over all sections (see [horizontalLinks]), not to a far
 * one in the same row; UP and DOWN use the section's own links ([withFocusLinks]), handled here so an off-screen
 * target is scrolled into view before it takes focus. At the outer edges LEFT, RIGHT and UP keep their default
 * behavior; DOWN with no lower tile stays in the grid.
 *
 * Scrolling: only [GridScroller] scrolls, besides the user's finger. When the focused or held tile goes to another
 * section, the row goes to that section's resting position, with its start at the left margin. Inside a section it moves
 * only if the section is wider than the screen. When the layout changes, what is in use keeps its place on screen.
 *
 * Keys: every tile is identified by [LauncherItem.key] (packageName for apps, `folder:<id>` for
 * folders, `widget:clock` for the clock, `widget:more` for "more apps"). [movingPackage],
 * [onTileFocused] and [onLongPressSelect] carry that key.
 *
 * Move mode: a long press on a tile calls [onLongPressSelect] with its key and its window bounds.
 * The caller stores the picked-up key and passes it back as [movingPackage], which draws that tile
 * with a stronger outline and scale, above the other tiles. This grid does not reorder tiles. When the
 * caller does, every tile whose place changed slides to its new one (see [TileMotion]), if [moveAnimations].
 * While a tile is moving, every section shows its free cells as slots, including empty columns that are not
 * there at rest. They are only drawn: they take no focus and no clicks. [moveStep] finds the next cell.
 *
 * Touch, only with [editing] and [onTouchDrop]: a finger that stays still on a tile lifts it and drags it to any cell (see
 * [TileDrag]). This grid does show that move before it is saved. Released without moving it, [onLongPressSelect] is called,
 * as for a long press. BACK, a second finger or leaving the mode put the tile back. A quick swipe scrolls, and a tap is a
 * click. The grid does not scroll by itself after a drag until focus is restored with [restoreFocusSignal].
 *
 * @param cornerRadiusDp Corner radius of tiles, widgets, slots and their outlines. 0 is square.
 * @param sections Sections in display order, empty ones included (they are skipped). The "more apps"
 * tile is drawn only in the section whose pins hold it, else in the last non-empty one, after its other tiles.
 * @param onAppClick Called with the packageName of an app tile on click.
 * @param onFolderClick Called with the folder id of a folder tile and its window bounds on click.
 * @param focusedPackage Reads the last focused item key, or null for the first tile. Read only inside effects.
 * @param onTileFocused Called with the key of each tile that gains focus.
 * @param movingPackage Item key picked up for moving, or null if none.
 * @param onSlotSelect Edit mode with nothing held: a free cell was selected (OK on release, or a tap), once.
 * @param onSlotFocused A free cell took focus, in edit mode with nothing held. Use [focusSlot] to bring it back.
 * @param focusSlot Cell to restore focus to, instead of the tile of [focusedPackage], when not null (on layout changes
 * and on [restoreFocusSignal]); the grid scrolls to it. If the cell is not a slot any more (left the mode, or a tile
 * took it), the tile that covers it gets focus, else the nearest tile of its section. Clear it when it no longer applies.
 * Focus on a slot in the grid's focus report has the key [slotKey].
 * @param editing Edit mode is on. With [movingPackage] null nothing is held: the layout is the one of move mode (slots,
 * empty sections with their title, one extra column at the right of each non-empty section), tiles take focus and LEFT, RIGHT, UP
 * and DOWN as in normal mode, and slots are never focusable. With a held tile, as before.
 * @param onLongPressSelect Called with the item key and the tile's unscaled window bounds on long press.
 * @param onTouchDragStart A finger lifted the tile with this key: it is the tile in use now, and a tile held with the remote
 * ([movingPackage]) must be dropped. Do not set [movingPackage] to it and do not request a focus restore.
 * @param onTouchDrop The tile with this key was dropped on another cell: save all the pins in one update, as those of
 * [MoveStep.pins]. Not called when the drag is cancelled or ends where it began. Null switches the touch drag off.
 * @param restoreFocusSignal Change this value to restore focus to [movingPackage] or [focusedPackage].
 * The first value is not a request.
 * @param focusEnabled False while focus belongs elsewhere (for example, an open panel). The grid does not
 * request focus then. When it turns true, a pending signal is applied.
 * @param weather Current weather for the clock tile, or null to show the clock with "Elegir ciudad".
 * @param onClockClick Called when the clock tile is clicked. The caller opens the city picker.
 * @param onMoreAppsClick Called when the "more apps" tile is clicked. The caller opens the full app list.
 * @param forecast Daily forecast for the weekly weather tile, or empty to show "Elegir ciudad".
 * @param systemStats Readings for the system tile. Collected only while that tile is visible and started.
 * @param onWeeklyWeatherClick Called when the weekly weather tile is clicked.
 * @param onSystemClick Called when the system tile is clicked.
 * @param networkState Connection for the network block. Passed to the tiles as a provider read by that tile only, so a
 * change recomposes it and no other tile.
 * @param recentApps Apps for the recent apps block (the first [RECENT_APPS_MAX_ICONS] are drawn), read the same way.
 * @param onWallpapersClick Called when the wallpapers tile is clicked.
 * @param onNetworkClick Called when the network block is clicked.
 * @param onRecentAppsClick Called with the window bounds of the recent apps block when it is clicked.
 * @param onSimpleClockClick Called when the simple clock block is clicked.
 * @param onCalendarClick Called when the calendar block is clicked.
 * @param clockCells Clock size: [CLOCK_CELLS_SMALL] for 2x1, [CLOCK_CELLS_LARGE] for the 2x2 square.
 * @param weekCells Weekly weather width in columns: [WEEK_CELLS_SMALL] or [WEEK_CELLS_LARGE] (one row high).
 * @param tileAnimations True to make tiles appear and disappear (a short fade and scale) as they cross the grid's
 * right edge while scrolling (see [TileEdge]). A tile cut by that edge is hidden. False adds no effect
 * and no scroll reads. Independent of [moveAnimations].
 * @param moveAnimations True to slide tiles to their new places, and to scroll smoothly to the moved tile, when
 * the layout changes while [movingPackage] is set. False places them at once, with no extra work. Independent of
 * [tileAnimations].
 * @param animateEntrance True to play the entrance (see [GridEntrance]) when the first tiles of this process arrive. Read
 * only then; the grid remembers that it was played or skipped, so the caller keeps nothing. The first key press ends it.
 * @param cellsPerColumn Cell rows per column, clamped to [MIN_CELLS_PER_COLUMN]..[MAX_CELLS_PER_COLUMN].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MetroTileGrid(
    sections: List<LauncherSection>,
    networkState: NetworkState,
    recentApps: List<AppItem>,
    onAppClick: (packageName: String) -> Unit,
    onFolderClick: (folderId: String, bounds: Rect) -> Unit,
    focusedPackage: () -> String? = NoFocusedPackage,
    onTileFocused: (packageName: String) -> Unit = {},
    movingPackage: String? = null,
    editing: Boolean = false,
    onSlotSelect: (slot: SlotTarget, bounds: Rect) -> Unit = NoSlotSelect,
    onSlotFocused: (slot: SlotTarget) -> Unit = NoSlotFocused,
    focusSlot: SlotTarget? = null,
    onLongPressSelect: (key: String, bounds: Rect) -> Unit = NoLongPressSelect,
    onTouchDragStart: (key: String) -> Unit = NoDragStart,
    onTouchDrop: ((key: String, pins: Map<String, Map<String, TilePin>>) -> Unit)? = null,
    restoreFocusSignal: Int = 0,
    focusEnabled: Boolean = true,
    weather: WeatherInfo? = null,
    onClockClick: () -> Unit = NoClick,
    onMoreAppsClick: () -> Unit = NoClick,
    forecast: List<DailyForecast> = emptyList(),
    systemStats: Flow<SystemStats> = NoSystemStats,
    onWeeklyWeatherClick: () -> Unit = NoClick,
    onSystemClick: () -> Unit = NoClick,
    onWallpapersClick: () -> Unit = NoClick,
    onNetworkClick: () -> Unit = NoClick,
    onRecentAppsClick: (bounds: Rect) -> Unit = NoBoundsClick,
    onSimpleClockClick: () -> Unit = NoClick,
    onCalendarClick: () -> Unit = NoClick,
    clockCells: Int = CLOCK_CELLS_LARGE,
    weekCells: Int = WEEK_CELLS_LARGE,
    tileAnimations: Boolean = true,
    moveAnimations: Boolean = true,
    animateEntrance: Boolean = true,
    cellsPerColumn: Int = DEFAULT_CELLS_PER_COLUMN,
    modifier: Modifier = Modifier,
    colors: TileColors = DefaultTileColors,
    cornerRadiusDp: Int = 0,
) {
    val cells = cellsPerColumn.coerceIn(MIN_CELLS_PER_COLUMN, MAX_CELLS_PER_COLUMN)
    // Groups one viewport ahead and one behind are composed and measured in idle time (not in a frame), so the
    // first D-pad move to a new group finds it ready. Tiles there are gated by LocalTileVisible.
    val cacheWindow = remember { LazyLayoutCacheWindow(aheadFraction = CACHE_WINDOW_VIEWPORTS, behindFraction = CACHE_WINDOW_VIEWPORTS) }
    val listState = rememberLazyListState(cacheWindow = cacheWindow)
    val scope = rememberCoroutineScope()
    val scroller = remember(listState, scope) { GridScroller(listState, scope) }
    val drag = remember(scroller) { TileDrag(listState, scroller, scope) }
    // During a touch drag, and until its drop is stored, the sections as they are with the tile on the cell under it.
    val dragPins = drag.pins
    val shownSections = remember(sections, dragPins) { if (dragPins == null) sections else sections.withPins(dragPins) }
    // The held tile, with the remote or with a finger. With a finger nothing takes focus or scrolls to it.
    val movingKey = drag.heldKey ?: movingPackage
    val canFocus = focusEnabled && drag.heldKey == null
    // Move mode changes the layout too: it adds the empty columns a tile can be moved to, and the slots.
    val memory = remember { GridMemory() }
    val packer = remember { SectionPacker() }
    // Edit mode: a tile is held (movingKey) or not (editing only). Held: as many extra columns as the tile is wide;
    // not held: one. Picking up or dropping changes the width, which animates like any move and keeps focus.
    val modeKey = movingKey ?: if (editing) EDITING_IDLE else null
    // R95: the slots a held tile may use are fixed at pick-up, from the stored sections, and kept until it is dropped.
    val heldSlots = Snapshot.withoutReadObservation { heldSlotsFor(memory, movingKey, sections, cells, clockCells, weekCells) }
    val sectionGroups = remember(shownSections, cells, clockCells, weekCells, modeKey, heldSlots) {
        packer.pack(shownSections, cells, clockCells, weekCells, modeKey, heldSlots)
    }
    // Providers backed by state: only the tile that calls one reads it, so a new value does not recompose the others.
    val latestNetwork = rememberUpdatedState(networkState)
    val latestRecents = rememberUpdatedState(recentApps)
    val networkProvider: () -> NetworkState = remember(latestNetwork) { { latestNetwork.value } }
    val recentsProvider: () -> List<AppItem> = remember(latestRecents) { { latestRecents.value } }
    // LEFT and RIGHT targets, by key, computed with the layout. Not in the cached groups: they depend on the
    // neighbours. Off in move mode, where those keys move the tile.
    // Edit mode with nothing held: free cells are focusable and all four directions walk cells (tiles and slots).
    val slotsFocusable = editing && movingKey == null
    // One map for all four directions. LEFT/RIGHT span sections; UP/DOWN come from the packer, or from the nearest
    // cell when slots are focusable. No FocusRequester is put in focus properties: the step below scrolls first.
    val links = remember(sectionGroups, movingKey == null, slotsFocusable) {
        when {
            slotsFocusable -> horizontalLinks(sectionGroups, withSlots = true)
            movingKey == null -> horizontalLinks(sectionGroups)
            else -> HorizontalLinks.Empty
        }
    }
    // Decided when the first tiles arrive, in the same composition, so no frame shows them before the entrance.
    val entrance = remember { newGridEntrance() }
    val hasTiles = sectionGroups.isNotEmpty()
    remember(hasTiles) { hasTiles && animateEntrance && entrance?.prepare(sectionGroups) == true }
    val positions = remember(sectionGroups, cells) { tilePositions(sectionGroups, cells) }
    val allItems = remember(sections) { sections.flatMap { it.items } }
    // The same map while the colors are the same, so a new order does not recompose the groups.
    val backgrounds = remember(allItems) {
        memory.previousBackgrounds = memory.backgrounds
        val assigned = assignTileBackgrounds(allItems)
        if (assigned != memory.backgrounds) memory.backgrounds = assigned
        memory.backgrounds
    }
    if (entrance != null) LaunchedEffect(hasTiles) { if (hasTiles) entrance.run(listState) }
    // Kept across list refreshes so a tile's requester is the same object while its key stays in the list.
    val requesters = remember { HashMap<String, FocusRequester>() }
    // Drop requesters of items that left the list, so the map does not grow with uninstalled apps.
    remember(allItems, slotsFocusable) {
        val live = allItems.mapTo(HashSet(allItems.size)) { it.key }
        // Slot requesters stay while slots are focusable; outside that state there are none.
        requesters.keys.retainAll { it in live || (slotsFocusable && it.startsWith(SLOT_KEY_PREFIX)) }
    }
    val focusReport = remember { FocusReport() }
    val latestPositions by rememberUpdatedState(positions)
    val latestMoving by rememberUpdatedState(movingKey)
    val latestFocusEnabled by rememberUpdatedState(canFocus)
    // A focus report scrolls only when it is about what is in use: not while a panel is open, nor from a neighbour that
    // the system focuses while the held tile is composed again.
    val onFocusLanded: (key: String) -> Unit = remember(scroller) {
        { key -> if (latestFocusEnabled && (latestMoving == null || latestMoving == key)) scroller.onFocusLanded(key) }
    }
    val latestSlotFocused by rememberUpdatedState(onSlotFocused)
    val onSlotLanded: (slot: SlotTarget) -> Unit = remember(onFocusLanded) {
        { slot ->
            onFocusLanded(slot.key())
            latestSlotFocused(slot)
        }
    }
    // Where everything is, in pixels. Built here and not below, so that the scroll position follows a new layout before
    // the row is measured with it. The height is the one of the last layout, and null before the first one.
    val knownHeight = memory.maxHeight
    val geometry = if (knownHeight == null) null else rememberGridGeometry(sectionGroups, cellSizeFor(knownHeight, cells), cells)
    val scrollShift = remember(geometry) {
        memory.previous = memory.groups
        memory.groups = sectionGroups
        geometry?.let {
            // With focus outside the grid (the top bar), what had it last.
            val anchorKey = Snapshot.withoutReadObservation {
                movingKey ?: memory.heldKey ?: drag.viewKey ?: focusReport.focusedKey ?: focusReport.packageName ?: focusedPackage()
            }
            // The focused tile is not in this layout: the row goes straight to where the tile that gets its focus is whole,
            // so that scroll is part of the same slide and not another movement after it.
            val remembered = Snapshot.withoutReadObservation { focusedPackage() }
            noteRemovedFocus(focusReport, remembered, memory.previous, sectionGroups, shownSections)
            // Once the focus is on its new tile, later layout changes follow the normal rule.
            val gone = focusReport.gone?.takeIf { it.resolvedKey == null }
            val next = if (gone == null || movingKey != null || !moveAnimations) {
                null
            } else {
                focusSlot?.let { slot -> findSlotTarget(sectionGroups, slot) } ?: findTargetAfter(sectionGroups, gone)
            }
            val entering = next != null && sectionGroups[next.groupIndex].sectionId != gone?.cell?.sectionId
            scroller.onLayout(it, anchorKey, next?.key, entering)
        }
    }
    // Read above in the pass that drops the tile: it is still what must stay in place.
    SideEffect {
        memory.heldKey = movingKey
        drag.update(
            DragInput(
                sections = sections,
                groups = sectionGroups,
                cells = cells,
                clockCells = clockCells,
                weekCells = weekCells,
                enabled = editing && focusEnabled && onTouchDrop != null,
                animated = moveAnimations,
                onStart = onTouchDragStart,
                onDrop = onTouchDrop ?: { _, _ -> },
                onHold = onLongPressSelect,
            ),
        )
    }
    // Before the caller's own, which would leave the mode.
    if (drag.heldKey != null) BackHandler { drag.cancel() }
    val latestGroups by rememberUpdatedState(sectionGroups)
    val latestMoveAnimations by rememberUpdatedState(moveAnimations)
    val inputModeManager = LocalInputModeManager.current
    // A touch clears the focus of the whole screen, and the next key press gives it to the first tile. While a tile is
    // held it gets the focus back, whatever took it. Waits a few frames, as a tile that changes lazy item loses it too
    // and the restore below handles that. In touch mode nothing can have focus: the next key press ends that mode.
    val heldFocus = remember { HeldFocusJob() }
    val onHeldFocusLost: () -> Unit = remember(scroller, focusReport, inputModeManager) {
        {
            if (latestMoving != null && heldFocus.job?.isActive != true) {
                heldFocus.job = scope.launch {
                    repeat(SCROLL_FOCUS_SETTLE_FRAMES) { withFrameNanos { } }
                    val key = latestMoving
                    val lost = latestFocusEnabled && focusReport.focusedKey != key && inputModeManager.inputMode != InputMode.Touch
                    val index = if (key != null && lost) latestGroups.indexOfFirst { it.group.columns.any { column -> column.holds(key) } } else -1
                    if (key != null && index >= 0) {
                        scroller.recover(key, smooth = latestMoveAnimations)
                        listState.awaitShown(index)
                        // Dropped meanwhile: the drop has its own restore.
                        if (latestMoving == key) requesters.getOrPut(key) { FocusRequester() }.requestWhenAttached()
                    }
                }
            }
        }
    }
    val onFocused: (packageName: String) -> Unit = remember(focusReport, drag, onTileFocused, onFocusLanded, onHeldFocusLost) {
        { packageName ->
            drag.releaseView()
            focusReport.noteFocus(packageName)
            focusReport.packageName = packageName
            focusReport.focusedKey = packageName
            focusReport.position = latestPositions[packageName] ?: focusReport.position
            onFocusLanded(packageName)
            onTileFocused(packageName)
            if (latestMoving != packageName) onHeldFocusLost()
        }
    }
    // The removed tile is still there: the row composes its items again later, when it is measured. So the focus goes to the
    // next tile now, if that one is composed. If the removed tile left with the focus, the system would give it to the
    // first thing on the screen, the gear. The effect below covers a target that is not composed yet.
    SideEffect {
        val gone = focusReport.gone
        if (gone != null && gone.hadFocus && gone.resolvedKey == null && canFocus && movingKey == null) {
            val target = focusSlot?.let { findSlotTarget(sectionGroups, it) } ?: findTargetAfter(sectionGroups, gone)
            val requester = target?.let { requesters[it.key] }
            if (requester != null) {
                gone.resolvedKey = target.key
                if (!runCatching { requester.requestFocus() }.getOrDefault(false)) gone.resolvedKey = null
            }
        }
    }
    val latestLinks by rememberUpdatedState(links)
    val hop = remember { FocusHop() }
    val latestFocused by rememberUpdatedState(focusedPackage)
    val latestEditing by rememberUpdatedState(editing)
    val latestFocusSlot by rememberUpdatedState(focusSlot)
    // The signal value last applied. The first value is not a request.
    val signal = remember { RestoreSignal(restoreFocusSignal) }
    // The screen was touched since the grid last gave the focus to a tile with the remote in use: a restore then leaves the
    // view as the finger left it, if its tile is whole on it. Never set with the remote alone.
    val touch = remember { TouchView() }
    LaunchedEffect(inputModeManager) {
        snapshotFlow { inputModeManager.inputMode }.collect { if (it == InputMode.Touch) touch.used = true }
    }

    // Runs on first load, when the sections change, and when move mode starts or ends. Skipped while focus
    // belongs elsewhere: the restore runs when focus is enabled again (see the signal effect below).
    LaunchedEffect(sectionGroups, movingKey, editing) {
        // The pass that leaves the mode still follows the focused tile: empty sections go and its group index changes.
        val active = latestMoving != null || latestEditing
        val inMove = active || memory.wasMoving
        memory.wasMoving = active
        // The tile in use changed size (menu): its frame animates and it may now reach past the screen edge, so it
        // keeps focus and is scrolled into view, as in move mode.
        val sizes = tileSizes(latestGroups)
        val previousSizes = memory.sizes
        memory.sizes = sizes
        val resizedKey = (latestMoving ?: latestFocused())?.takeIf { previousSizes[it] != null && previousSizes[it] != sizes[it] }
        val follow = inMove || resizedKey != null
        // A tile is held: whatever was pending about a removed tile no longer applies.
        if (latestMoving != null) focusReport.gone = null
        // After a touch drag the view is the finger's: no scroll to the tile in use until the remote is used.
        if (latestFocusEnabled && drag.viewKey == null) {
            val key = latestMoving ?: latestFocused()
            // The focused tile left the home screen: focus goes to the slot at its cell, else the tile there, else the
            // nearest (see findSlotTarget), whatever focus did in between.
            val gone = focusReport.gone
            val goneCell = gone?.cell
            // The first layout is placed at once; after it, "Mover apps" off means no animated scroll in move mode.
            val smooth = previousSizes.isNotEmpty() && (!inMove || latestMoveAnimations)
            restoreTileFocus(
                groups = latestGroups,
                focusedPackage = key,
                // Not when the focus is elsewhere, such as in the top bar: it stays there.
                force = follow || gone?.hadFocus == true,
                slot = (latestFocusSlot ?: goneCell).takeIf { latestMoving == null },
                keepFocus = true,
                smooth = smooth,
                stay = touch.used,
                focusReport = focusReport,
                listState = listState,
                scroller = scroller,
                requesters = requesters,
                cells = cells,
            )
            gone?.onRestored()
            // A held tile that moved, or a tile that changed size, keeps its focus, so no focus request follows it.
            if (follow && key != null && goneCell == null && (latestFocusSlot == null || latestMoving != null)) {
                scroller.reveal(key, smooth, held = latestMoving != null, stay = touch.used)
            }
        }
    }
    // An explicit restore request, applied once focus is enabled. Forced, so it works even when the
    // tile already has focus. Keyed on focusEnabled too, so a request made while focus was elsewhere
    // is applied when the grid gets focus back.
    LaunchedEffect(restoreFocusSignal, canFocus) {
        if (canFocus && restoreFocusSignal != signal.applied) {
            drag.releaseView()
            signal.applied = restoreFocusSignal
            val gone = focusReport.gone
            restoreTileFocus(
                groups = latestGroups,
                focusedPackage = latestMoving ?: latestFocused(),
                slot = (latestFocusSlot ?: gone?.cell).takeIf { latestMoving == null },
                force = true,
                keepFocus = false,
                smooth = latestMoving == null || latestMoveAnimations,
                stay = touch.used || inputModeManager.inputMode == InputMode.Touch,
                focusReport = focusReport,
                listState = listState,
                scroller = scroller,
                requesters = requesters,
                cells = cells,
            )
            gone?.onRestored()
            // In touch mode no tile can take the focus: the first key asks for it again.
            if (inputModeManager.inputMode != InputMode.Touch) touch.used = false
        }
    }

    val longPress: (key: String, bounds: Rect) -> Unit = remember(drag, onLongPressSelect) {
        { key, bounds -> if (!drag.ownsTouch) onLongPressSelect(key, bounds) }
    }
    val touchDrag = if (editing && onTouchDrop != null) Modifier.tileDrag(drag) else Modifier
    CompositionLocalProvider(LocalTileCorner provides cornerRadiusDp.dp) {
        BoxWithConstraints(modifier = modifier.fillMaxSize().then(touchDrag)) {
            val cell = cellSizeFor(maxHeight, cells)
            val density = LocalDensity.current
            val metrics = remember(cell, cells, density) {
                gridMetrics(cell, cells, density)
            }
            SideEffect { memory.maxHeight = maxHeight }
            // Another one only in the first pass, or when the height changed: the one above could not know this height.
            val placed = geometry?.takeIf { it.metrics == metrics } ?: rememberGridGeometry(sectionGroups, cell, cells)
            // Always told, also when a height that changed comes back: the scroller must not keep the other layout. The one it
            // has already changes nothing.
            remember(placed) { scroller.onLayout(placed, anchorKey = movingKey ?: focusReport.packageName) }
            // Built here, in the composition that lays out the new places, so no frame shows a tile jump.
            val motionTracker = remember { TileMotionTracker() }
            val motion = remember(motionTracker, placed, moveAnimations, modeKey != null) {
                if (moveAnimations) {
                    motionTracker.update(placed, moving = modeKey != null, shift = scrollShift)
                } else {
                    motionTracker.clear()
                    null
                }
            }
            if (motion != null) LaunchedEffect(motion) { motion.run() }
            // A layout change shows or hides tiles at once, except during a move slide, where they fade as they slide.
            val edge = if (tileAnimations) {
                rememberTileEdge(listState, sectionGroups, metrics, movingKey = movingKey, editing = editing, atOnce = motion == null)
            } else {
                null
            }
            SideEffect {
                drag.edge = edge
                edge?.droppedKey = drag.viewKey
            }
            val motions = if (moveAnimations) motionTracker else null
            val content = remember(
                cell, colors, requesters, focusReport, edge, motions, entrance, slotsFocusable, onSlotSelect, onSlotLanded, weather, forecast, systemStats, onAppClick,
                onFolderClick, longPress, onFocused, onClockClick, onMoreAppsClick, onWeeklyWeatherClick,
                onSystemClick, onWallpapersClick, networkProvider, recentsProvider, onNetworkClick, onRecentAppsClick,
                onSimpleClockClick, onCalendarClick,
            ) {
                GridContent(
                    cell = cell,
                    colors = colors,
                    requesters = requesters,
                    focusReport = focusReport,
                    edge = edge,
                    motions = motions,
                    entrance = entrance,
                    weather = weather,
                    forecast = forecast,
                    systemStats = systemStats,
                    onAppClick = onAppClick,
                    onFolderClick = onFolderClick,
                    onLongPressSelect = longPress,
                    slotsFocusable = slotsFocusable,
                    onSlotSelect = onSlotSelect,
                    onSlotFocused = onSlotLanded,
                    onTileFocused = onFocused,
                    onClockClick = onClockClick,
                    onMoreAppsClick = onMoreAppsClick,
                    onWeeklyWeatherClick = onWeeklyWeatherClick,
                    onSystemClick = onSystemClick,
                    onWallpapersClick = onWallpapersClick,
                    networkState = networkProvider,
                    recentApps = recentsProvider,
                    onNetworkClick = onNetworkClick,
                    onRecentAppsClick = onRecentAppsClick,
                    onSimpleClockClick = onSimpleClockClick,
                    onCalendarClick = onCalendarClick,
                )
            }
            // Under the row: what it no longer draws, while that fades or slides away.
            if (motion != null) {
                RemovedTiles(motion, scroller, content) { key ->
                    backgrounds[key] ?: memory.previousBackgrounds[key] ?: TILE_ACCENT_CYCLE.first()
                }
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides NoBringIntoView) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxSize()
                        .onFocusChanged {
                            if (!it.hasFocus) {
                                focusReport.focusedKey = null
                                onHeldFocusLost()
                            }
                        }
                        // Before the tiles, so it runs even when the target is not composed yet.
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown) {
                                entrance?.finish()
                                touch.used = false
                            }
                            if (event.type != KeyEventType.KeyDown || !latestFocusEnabled) return@onPreviewKeyEvent false
                            // A held tile is moved with the D-pad by the caller: leave those keys alone.
                            if (latestMoving != null && (event.key == Key.DirectionUp || event.key == Key.DirectionDown)) {
                                return@onPreviewKeyEvent false
                            }
                            val targets = when (event.key) {
                                Key.DirectionRight -> latestLinks.right
                                Key.DirectionLeft -> latestLinks.left
                                Key.DirectionUp -> latestLinks.up
                                Key.DirectionDown -> latestLinks.down
                                else -> return@onPreviewKeyEvent false
                            }
                            val handled = hop.step(targets, focusReport, listState, scroller, requesters, scope)
                            // With no lower tile, DOWN stays in the grid. UP with no target goes on to the top bar;
                            // LEFT and RIGHT at the outer edges keep their default behavior.
                            handled || (event.key == Key.DirectionDown && latestMoving == null && focusReport.focusedKey != null)
                        },
                    state = listState,
                    contentPadding = GRID_CONTENT_PADDING,
                    horizontalArrangement = GRID_ROW_ARRANGEMENT,
                ) {
                    // The keys follow the tiles of a group when it only shifts (see SectionPacker), so its tiles are kept.
                    itemsIndexed(
                        items = sectionGroups,
                        key = { _, sectionGroup -> sectionGroup.key },
                        contentType = { _, _ -> GROUP_CONTENT_TYPE },
                    ) { index, sectionGroup ->
                        // True only while the group is in the visible items; cache-window groups read false.
                        val visible by remember(listState, sectionGroup.key) {
                            derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.key == sectionGroup.key } }
                        }
                        CompositionLocalProvider(LocalTileVisible provides visible) {
                            // Only what this group draws, not its place in the grid, so a step elsewhere skips it.
                            TileGroupItem(
                                group = sectionGroup.group,
                                sectionId = sectionGroup.sectionId,
                                title = sectionGroup.title,
                                endsSection = sectionGroup.endsSection,
                                extraWidth = placed.extraWidth(index),
                                movingKey = movingPackage?.takeIf { key -> drag.heldKey == null && sectionGroup.group.columns.any { it.holds(key) } },
                                hiddenKey = drag.tile?.key?.takeIf { key -> sectionGroup.group.columns.any { it.holds(key) } },
                                backgrounds = backgrounds,
                                grid = content,
                            )
                        }
                    }
                }
            }
            DraggedTileLayer(drag, content) { key -> backgrounds[key] ?: TILE_ACCENT_CYCLE.first() }
        }
    }
}

/** The [GridGeometry] of [groups] with cells of [cell], built again only when one of them, or a title, changes. */
@Composable
private fun rememberGridGeometry(groups: List<SectionGroup>, cell: Dp, cells: Int): GridGeometry {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val context = LocalContext.current
    // The names follow the language, so they are resolved again with the configuration, not on every recomposition.
    val titles = remember(groups, context, LocalConfiguration.current) {
        val names = HashMap<String, String>()
        for (group in groups) if (group.title != null) names[group.sectionId] = sectionTitleOf(context, group.sectionId, group.title)
        names
    }
    // Measured as SectionTitle draws them, so a section that has not been on screen yet has its real width too.
    val titleWidths = remember(titles, cell, density, measurer) {
        val constraints = with(density) {
            Constraints(maxWidth = (cell * SECTION_TITLE_MAX_CELLS).roundToPx(), maxHeight = SECTION_TITLE_BAND.roundToPx())
        }
        titles.mapValues { (_, title) ->
            measurer.measure(
                text = title,
                style = SECTION_TITLE_STYLE,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = constraints,
                density = Density(density.density, fontScale = 1f),
            ).size.width
        }
    }
    return remember(groups, cell, cells, density, titleWidths) {
        GridGeometry(groups, gridMetrics(cell, cells, density), titleWidths)
    }
}

private fun gridMetrics(cell: Dp, cells: Int, density: Density): GridMetrics = with(density) {
    GridMetrics(cell.roundToPx(), TILE_GUTTER.roundToPx(), SectionTrailingGap.roundToPx(), cells)
}

/**
 * One focus hop per key press, in any direction, to a precomputed target (see [horizontalLinks]). A target in a group
 * that is on screen takes focus at once. Otherwise the target takes focus as soon as the scroll brings its group in.
 * While that scroll is pending, the next press continues from the pending target, so held keys and fast
 * presses walk the links without waiting for the scroll, which goes on to the last target. The requester is only
 * used after the target has been composed. Plain holder, not state.
 */
private class FocusHop {
    private var pending: String? = null
    private var job: Job? = null

    /** True when the press was handled; false leaves it to the default search (the edges of the grid). */
    fun step(
        links: Map<String, HorizontalLink>,
        focusReport: FocusReport,
        listState: LazyListState,
        scroller: GridScroller,
        requesters: MutableMap<String, FocusRequester>,
        scope: CoroutineScope,
    ): Boolean {
        val from = pending ?: focusReport.focusedKey ?: return false
        val link = links[from] ?: return false
        val requester = requesters.getOrPut(link.key) { FocusRequester() }
        job?.cancel()
        if (listState.shows(link.groupIndex)) {
            pending = null
            // Before the focus, so its report finds that the scroll is decided.
            scroller.reveal(link.key, from = from)
            return runCatching { requester.requestFocus() }.isSuccess
        }
        pending = link.key
        scroller.reveal(link.key, from = from)
        job = scope.launch {
            listState.awaitShown(link.groupIndex)
            requester.requestWhenAttached()
            pending = null
        }
        return true
    }
}

/** The running return of the focus to the held tile, one at a time. Plain holder, not state. */
private class HeldFocusJob {
    var job: Job? = null
}

/** See where the grid creates it. Plain holder, not state: it is only read and written from effects and key handlers. */
private class TouchView {
    var used = false
}

/** The [HeldSlots] of the tile [movingKey], taken when it is picked up and kept while it is held. Null with nothing held. */
private fun heldSlotsFor(
    memory: GridMemory,
    movingKey: String?,
    sections: List<LauncherSection>,
    cells: Int,
    clockCells: Int,
    weekCells: Int,
): HeldSlots? {
    if (movingKey == null || movingKey == EDITING_IDLE) {
        memory.heldSlots = null
    } else if (memory.heldSlots?.key != movingKey) {
        memory.heldSlots = heldSlotsOf(sections, movingKey, cells, clockCells, weekCells)
    }
    return memory.heldSlots
}

/** Last signal value applied by the grid. Plain holder, not state: it is only read and written from effects. */
private class RestoreSignal(var applied: Int)

/** What the grid keeps from one layout to the next. Plain holder, not state: see [RestoreSignal]. */
private class GridMemory {
    /** The slots reserved for the tile held now (see [heldSlotsFor]). */
    var heldSlots: HeldSlots? = null

    /** Whether a tile was moving at the last layout change. */
    var wasMoving = false

    /** The tile held at the last layout, or null. */
    var heldKey: String? = null

    /** Height given to the grid at the last layout. */
    var maxHeight: Dp? = null
    var groups: List<SectionGroup> = emptyList()

    /** The groups before the last layout change, to find where a tile that left the home screen was. */
    var previous: List<SectionGroup> = emptyList()

    /** Size of every tile at the last layout, to see which one changed. See [tileSizes]. */
    var sizes: Map<String, Int> = emptyMap()
    var backgrounds: Map<String, Color> = emptyMap()

    /** The colors before the last change, for a tile that was removed by it. */
    var previousBackgrounds: Map<String, Color> = emptyMap()
}

/** Package last reported as focused by a tile, and its global column-major position. Plain holder, not state. */
internal class FocusReport {
    var packageName: String? = null

    var position: Int = -1

    /** Key of the tile that has focus now, or null. Unlike [packageName], it is cleared when the focus is lost. */
    var focusedKey: String? = null

    /** Key that a running restore is about to focus, or null. */
    var wantedKey: String? = null

    /** The tile in use was removed from the home screen: where it was, until the user moves on from its fallback. */
    var gone: GoneFocus? = null

    /**
     * A focus report. Reports before the fallback was chosen (the system moving focus because the node left) do not
     * count; after that, focus anywhere but the fallback means the user moved it, and the pending removal is dropped.
     */
    fun noteFocus(key: String) {
        val pending = gone ?: return
        val resolved = pending.resolvedKey ?: return
        if (key != resolved) gone = null
    }

    /** The tile [key] left the composition, and its focus with it. */
    fun onTileGone(key: String) {
        if (focusedKey == key) focusedKey = null
    }
}

/** Columns and rows of every tile by item key, as one number. */
private fun tileSizes(groups: List<SectionGroup>): Map<String, Int> {
    val sizes = HashMap<String, Int>()
    for (sectionGroup in groups) {
        for (column in sectionGroup.group.columns) {
            for (tile in column.tiles) sizes[tile.item.key] = tile.span * SIZE_PACK + tile.rowSpan
        }
    }
    return sizes
}

private const val SIZE_PACK = 64

/** Global column-major position (column * cells + row) of every tile, by item key. */
private fun tilePositions(groups: List<SectionGroup>, cells: Int): HashMap<String, Int> {
    val positions = HashMap<String, Int>()
    for (sectionGroup in groups) {
        for (column in sectionGroup.group.columns) {
            for (tile in column.tiles) {
                positions[tile.item.key] = (sectionGroup.columnOffset + tile.column) * cells + tile.row
            }
        }
    }
    return positions
}

/**
 * Moves focus to the tile for [focusedPackage]. Unless [force] is set, skips the request when that tile
 * already has focus. If the saved tile is gone, the nearest tile is used and the stale saved key is
 * dropped. Scrolls only as [GridScroller.reveal] does, with an animation when [smooth] is set. With
 * [stay], not even then if the tile is whole on screen. With
 * [keepFocus], a tile on screen that has focus now is not asked to take it again, even with [force].
 */
private suspend fun restoreTileFocus(
    groups: List<SectionGroup>,
    focusedPackage: String?,
    slot: SlotTarget?,
    force: Boolean,
    keepFocus: Boolean,
    smooth: Boolean,
    stay: Boolean,
    focusReport: FocusReport,
    listState: LazyListState,
    scroller: GridScroller,
    requesters: MutableMap<String, FocusRequester>,
    cells: Int,
) {
    val gone = focusReport.gone?.takeIf { it.cell == slot }
    val target = slot?.let { findSlotTarget(groups, it) }
        // A removed tile has no key to look up: the nearest to where it was, not to where the system moved focus.
        ?: (if (gone != null) findTargetAfter(groups, gone) else findFocusTarget(groups, focusedPackage, focusReport.position, cells))
        ?: return
    // Before the report takes the new key below: it only says what is in use, not that it has the focus.
    val inUse = target.key == focusReport.packageName
    gone?.resolvedKey = target.key
    if (gone != null) {
        focusReport.packageName = target.key
    } else if (target.key != focusedPackage) {
        focusReport.packageName = null
    }
    if (!force && (inUse || gone != null)) return
    val requester = requesters.getOrPut(target.key) { FocusRequester() }
    val shown = listState.shows(target.groupIndex)
    if (shown && keepFocus && focusReport.focusedKey == target.key) return
    scroller.reveal(target.key, smooth, stay = stay)
    focusReport.wantedKey = target.key
    try {
        // Focus as soon as the tile's group comes in, not at the end of the scroll: keys are lost while nothing has focus.
        if (!shown) listState.awaitShown(target.groupIndex)
        requester.requestWhenAttached()
    } finally {
        if (focusReport.wantedKey == target.key) focusReport.wantedKey = null
    }
}

/** Waits until the lazy item at [index] is on screen, at most [SCROLL_SHOW_TIMEOUT_MS] (the user may stop the scroll). */
private suspend fun LazyListState.awaitShown(index: Int) {
    withTimeoutOrNull(SCROLL_SHOW_TIMEOUT_MS) { snapshotFlow { shows(index) }.first { it } }
}

/** Tries after a layout pass that has not happened yet at most this many times. */
private const val FOCUS_RETRIES = 3

/**
 * Requests focus, also when the tile is not attached yet because the layout info read by the caller is older than the
 * composition (the request then throws or fails). Retries after the next frame, which comes after composition and
 * layout, at most [FOCUS_RETRIES] times: no busy loop, and focus is not silently lost.
 */
private suspend fun FocusRequester.requestWhenAttached() {
    repeat(FOCUS_RETRIES) {
        if (runCatching { requestFocus() }.getOrDefault(false)) return
        withFrameNanos { }
    }
}

/** True when the lazy item at [index] is at least partly on screen. */
private fun LazyListState.shows(index: Int): Boolean = layoutInfo.visibleItemsInfo.any { it.index == index }

/**
 * Called when the layout changes. If the tile in use is in the last layout but not in this one, and it is not an app that
 * went into a folder, remembers where it was in [FocusReport.gone]. One value, resolved here and used by every focus pass,
 * so it does not depend on which event comes first. The tile in use is [remembered], the one the caller goes back to when
 * a panel closes, or the last one reported. A tile that was left before does not count.
 */
private fun noteRemovedFocus(
    report: FocusReport,
    remembered: String?,
    old: List<SectionGroup>,
    groups: List<SectionGroup>,
    sections: List<LauncherSection>,
) {
    if (old.isEmpty()) return
    val pending = report.gone
    if (pending != null) {
        // It came back (shown again in the same menu).
        if (findTile(groups, pending.key) != null) report.gone = null
        // A removal that is still pending counts, unless the tile that took its focus was removed too.
        else if (pending.resolvedKey?.let { findTile(old, it) != null && findTile(groups, it) == null } != true) return
    }
    if (remembered != null && findTile(groups, remembered) != null) return
    val key = listOfNotNull(remembered, report.packageName)
        .firstOrNull { findTile(groups, it) == null && findTile(old, it) != null } ?: return
    val (sectionGroup, tile) = findTile(old, key) ?: return
    val inFolder = sections.any { section ->
        section.items.any { it is FolderEntry && it.apps.any { app -> app.packageName == key } }
    }
    if (inFolder) return
    report.gone = GoneFocus(
        key = key,
        cell = SlotTarget(sectionGroup.sectionId, tile.column, tile.row),
        sectionOrder = sections.map { it.id },
        hadFocus = report.focusedKey == key || report.wantedKey == key,
    )
}

/**
 * Cell edge so that [cells] cells, their gutters and the subtitle band fill the height inside the padding.
 * The band is reserved once for the whole grid, so all tiles stay aligned in every section.
 */
private fun cellSizeFor(availableHeight: Dp, cells: Int): Dp =
    (availableHeight - GRID_VERTICAL_PADDING_TOTAL - SECTION_TITLE_BAND - TILE_GUTTER * (cells - 1)) / cells

/**
 * Places the optional subtitle above the tiles, at x = 0, in a band of [SECTION_TITLE_BAND] that every
 * group reserves. The subtitle (up to [SECTION_TITLE_MAX_CELLS] cells wide) runs over the columns of
 * the same section to the right, so the section's columns keep their pitch. When the whole section is narrower than
 * its subtitle, its last item gets [extraWidth] pixels (see [GridGeometry.extraWidth]), so it never overlaps the next
 * section. [trailing] is added after the content.
 */
@Composable
internal fun SectionGroupLayout(
    title: String?,
    cell: Dp,
    trailing: Dp,
    extraWidth: Int,
    titleState: TitleState? = null,
    titleEntrance: (() -> Float)? = null,
    titleSlide: (() -> Offset)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = {
            if (title != null) SectionTitle(title, titleState, titleEntrance, titleSlide)
            content()
        },
        modifier = modifier,
    ) { measurables, _ ->
        val band = SECTION_TITLE_BAND.roundToPx()
        // The tiles are always the last measurable; the subtitle, when present, is the first.
        val tiles = measurables.last().measure(Constraints())
        val header = if (title != null) {
            measurables.first().measure(
                Constraints(maxWidth = (cell * SECTION_TITLE_MAX_CELLS).roundToPx(), maxHeight = band),
            )
        } else {
            null
        }
        // The text width, for the right-edge rule. Written only when it changes: it evaluates the edge once, and no
        // composable reads it.
        val measured = header?.width ?: 0
        if (titleState != null && titleState.width != measured) titleState.width = measured
        layout(tiles.width + extraWidth + trailing.roundToPx(), band + tiles.height) {
            header?.place(0, 0)
            tiles.place(0, band)
        }
    }
}

/**
 * Subtitle of a section: one line, ellipsized at its maximum width. Not focusable. Sized with font
 * scale 1, like the clock tile, so the system font scale cannot grow it past [SECTION_TITLE_BAND].
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun SectionTitle(
    text: String,
    state: TitleState?,
    entrance: (() -> Float)?,
    slide: (() -> Offset)?,
    /** How visible it is, instead of [state], for the title of a section that is gone (see [RemovedTiles]). */
    shown: (() -> Float)? = null,
) {
    val density = LocalDensity.current
    val fixedScaleDensity = remember(density) { Density(density.density, fontScale = 1f) }
    CompositionLocalProvider(LocalDensity provides fixedScaleDensity) {
        Text(
            text = text,
            color = SECTION_TITLE_COLOR,
            style = SECTION_TITLE_STYLE,
            textAlign = TextAlign.Start,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Same fade and scale as the tiles at the right edge, read in the layer phase. Grows from its left side.
            modifier = if (state == null && entrance == null && slide == null) {
                Modifier
            } else {
                Modifier.graphicsLayer {
                    transformOrigin = TitleTransformOrigin
                    edgeFade(shown?.invoke() ?: state?.reveal?.amount?.floatValue ?: 1f)
                    if (slide != null) {
                        val offset = slide()
                        translationX = offset.x
                        translationY = offset.y
                    }
                    if (entrance != null) entranceFade(entrance())
                }
            },
        )
    }
}

private val TitleTransformOrigin = TransformOrigin(0f, 0.5f)

