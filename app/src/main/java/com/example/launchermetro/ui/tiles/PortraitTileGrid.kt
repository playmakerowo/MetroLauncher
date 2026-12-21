package com.example.launchermetro.ui.tiles

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.Density
import com.example.launchermetro.ui.navigation.OVERLAY_SCROLLBAR_MIN_THUMB
import com.example.launchermetro.ui.navigation.OVERLAY_SCROLLBAR_THUMB_COLOR
import com.example.launchermetro.ui.navigation.OVERLAY_SCROLLBAR_TRACK_COLOR
import com.example.launchermetro.ui.navigation.OVERLAY_SCROLLBAR_WIDTH
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.example.launchermetro.data.AppItem
import com.example.launchermetro.data.CalendarEntry
import com.example.launchermetro.data.ClockEntry
import com.example.launchermetro.data.MoreAppsEntry
import com.example.launchermetro.data.NetworkEntry
import com.example.launchermetro.data.RecentAppsEntry
import com.example.launchermetro.data.SimpleClockEntry
import com.example.launchermetro.data.SystemEntry
import com.example.launchermetro.data.WallpapersEntry
import com.example.launchermetro.data.WeeklyWeatherEntry
import com.example.launchermetro.data.DailyForecast
import com.example.launchermetro.data.FOLDER_KEY_PREFIX
import com.example.launchermetro.data.DEFAULT_CELLS_PER_COLUMN
import com.example.launchermetro.data.LauncherSection
import com.example.launchermetro.data.DEFAULT_PORTRAIT_COLUMNS
import com.example.launchermetro.data.MAX_CELLS_PER_COLUMN
import com.example.launchermetro.data.MAX_PORTRAIT_COLUMNS
import com.example.launchermetro.data.MIN_PORTRAIT_COLUMNS
import com.example.launchermetro.data.PortraitLayout
import com.example.launchermetro.data.MIN_CELLS_PER_COLUMN
import com.example.launchermetro.data.NetworkState
import com.example.launchermetro.data.SystemStats
import com.example.launchermetro.data.WeatherInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private const val PORTRAIT_GROUP_CONTENT_TYPE = "portraitGroup"
private const val PORTRAIT_FOCUS_RETRIES = 3
private const val PORTRAIT_SHOW_TIMEOUT_MS = 400L

/** Initial focus waits this long without a layout change, so apps still arriving do not make it run on a partial list. */
private const val PORTRAIT_FOCUS_SETTLE_MS = 300L

/** A restored scroll position that the content has not reached after this long is dropped. */
private const val PORTRAIT_RESTORE_WINDOW_MS = 2_000L

/** Scroll to show a section subtitle: ease-out, at most 200 ms (AGENTS.md §4). */
private const val PORTRAIT_TITLE_SCROLL_MS = 150

/** Room kept between a focused tile and the navigation bar: the focus scale overhang and a little more. */
private val PORTRAIT_FOCUS_MARGIN: Dp = TILE_GUTTER

private val PortraitContentPadding = PaddingValues(vertical = PORTRAIT_VERTICAL_PADDING)
private val NoPortraitSlotSelect: (SlotTarget, Rect) -> Unit = { _, _ -> }
private val NoPortraitSlotFocused: (SlotTarget) -> Unit = {}

/**
 * Portrait start screen for phones (R85): sections one below another, each with its subtitle, tiles on
 * [columns] columns (see [packPortrait]) and one vertical scroll. Same tiles, colors and callbacks as
 * [MetroTileGrid], but touch first and with no entrance animation. Landscape pins are never written. A section's tiles
 * are placed from its [LauncherSection.portraitLayout] for [columns] (free placement, holes stay), else densely in the
 * landscape order.
 *
 * Edge (R88): with [tileAnimations], a tile or a section title cut by the top of the navigation bar is hidden, with the
 * fade and scale of the right edge of landscape, on the vertical axis (see [PortraitEdge]). A hidden tile takes no taps.
 *
 * Edit mode (R87, R92), with [editing] and [onPortraitDrop]: a tap does nothing, empty sections show their title, every section
 * ends with empty rows (as many as the held tile is high), and a finger that stays still on a tile lifts it (see [PortraitDrag]).
 * The tile goes to the cell nearest to its own corner; only the tiles it overlaps move, sliding if [moveAnimations]. On release
 * [onPortraitDrop] gets the key, the target section and the full layouts of the sections that change, once; dropped where it
 * began nothing is called, and released without moving it calls [onLongPressSelect]. [onDragStart] says that a finger lifted
 * a tile.
 *
 * Each lazy item is a group of rows (see [PortraitGroup]), so a tile that spans two rows is never cut out of composition
 * while it is on screen. Tiles outside the visible items read [LocalTileVisible] false, so they run no timers or collectors.
 *
 * Focus (keyboard or D-pad): the default focus search walks the tiles and the focused one is brought into view by the lazy
 * column. Focus is requested only when something asked for it and the input is not touch: the first time tiles
 * arrive, when [restoreFocusSignal] changes (to [focusedPackage], or the nearest tile when it is gone), and when the
 * focused tile leaves the layout. While [focusEnabled] is false the grid never requests focus: the request is held until
 * it is true. [onTileFocused] reports each tile that gains focus. [focusedPackage] is read only inside effects.
 * The other parameters are as in [MetroTileGrid]; [onLongPressSelect] gets the key and the window bounds of the tile.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PortraitTileGrid(
    sections: List<LauncherSection>,
    networkState: NetworkState,
    recentApps: List<AppItem>,
    onAppClick: (packageName: String) -> Unit,
    onFolderClick: (folderId: String, bounds: Rect) -> Unit,
    focusedPackage: () -> String?,
    onTileFocused: (packageName: String) -> Unit,
    onLongPressSelect: (key: String, bounds: Rect) -> Unit,
    restoreFocusSignal: Int,
    focusEnabled: Boolean,
    weather: WeatherInfo?,
    onClockClick: () -> Unit,
    onMoreAppsClick: () -> Unit,
    forecast: List<DailyForecast>,
    systemStats: Flow<SystemStats>,
    onWeeklyWeatherClick: () -> Unit,
    onSystemClick: () -> Unit,
    onWallpapersClick: () -> Unit,
    onNetworkClick: () -> Unit,
    onRecentAppsClick: (bounds: Rect) -> Unit,
    onSimpleClockClick: () -> Unit,
    onCalendarClick: () -> Unit,
    clockCells: Int,
    weekCells: Int,
    editing: Boolean = false,
    onDragStart: (key: String) -> Unit = {},
    onPortraitDrop: ((key: String, sectionId: String, layouts: Map<String, PortraitLayout>) -> Unit)? = null,
    moveAnimations: Boolean = true,
    tileAnimations: Boolean = true,
    columns: Int = DEFAULT_PORTRAIT_COLUMNS,
    cellsPerColumn: Int = DEFAULT_CELLS_PER_COLUMN,
    modifier: Modifier = Modifier,
    colors: TileColors = DefaultTileColors,
    cornerRadiusDp: Int = 0,
) {
    val rows = cellsPerColumn.coerceIn(MIN_CELLS_PER_COLUMN, MAX_CELLS_PER_COLUMN)
    val listState = rememberLazyListState()
    val inputModeManager = LocalInputModeManager.current
    val memory = remember { PortraitMemory(restoreFocusSignal) }
    val scope = rememberCoroutineScope()
    val drag = remember(listState, scope, memory) { PortraitDrag(listState, scope, memory) }
    // While a tile is dragged, and until its drop is stored, the sections as they are with the tile at the place under the finger.
    val preview = drag.preview
    val home = remember(sections) { moreAppsHome(sections) }
    val shownSections = remember(sections, preview) { if (preview == null) sections else sections.withPortraitPreview(preview) }
    val cols = columns.coerceIn(MIN_PORTRAIT_COLUMNS, MAX_PORTRAIT_COLUMNS)
    // In edit mode every section ends with empty rows: one when nothing is held, else see [packPortrait] (reserved).
    val held = if (editing) drag.tile else null
    val reserved: Map<String, Int>? = remember(held, sections) {
        held?.let { h ->
            // Fixed for the whole drag: what the pick-up layout used without the held tile, plus the tile's height.
            sections.associate { section ->
                val used = h.start[section.id].orEmpty().filter { it.item.key != h.key }.maxOfOrNull { it.row + it.rowSpan } ?: 0
                section.id to used + h.tile.rowSpan
            }
        }
    }
    val groups = remember(shownSections, rows, clockCells, weekCells, cols, editing, home, reserved) {
        packPortrait(shownSections, rows, clockCells, weekCells, cols, includeEmpty = editing, home = home, reserved = reserved)
    }
    // The position the list was created with: restored after a rotation or a return. It is kept until the content is big
    // enough to hold it, because the first layouts may have only a few items and would clamp it away.
    if (memory.capturedFor !== listState) {
        memory.capturedFor = listState
        Snapshot.withoutReadObservation {
            memory.restoreIndex = listState.firstVisibleItemIndex
            memory.restoreOffset = listState.firstVisibleItemScrollOffset
        }
    }
    val report = remember { FocusReport() }
    val requesters = remember { HashMap<String, FocusRequester>() }

    // Keys in reading order and the lazy item of each, for focus requests.
    val layout = remember(groups) { PortraitIndex(groups) }
    val latestLayout by rememberUpdatedState(layout)
    // Decided in the pass that brings the new layout, while the old tiles are still composed: the focused tile is gone.
    if (memory.indexedFor !== layout) {
        memory.indexedFor = layout
        val last = report.packageName
        memory.refocusPosition = if (report.focusedKey != null && last != null && last !in layout.groupOf) report.position else -1
        requesters.keys.retainAll(layout.groupOf.keys)
    }

    val allItems = remember(sections) { sections.flatMap { it.items } }
    val backgrounds = remember(allItems) { assignTileBackgrounds(allItems) }

    val latestNetwork = rememberUpdatedState(networkState)
    val latestRecents = rememberUpdatedState(recentApps)
    val networkProvider: () -> NetworkState = remember(latestNetwork) { { latestNetwork.value } }
    val recentsProvider: () -> List<AppItem> = remember(latestRecents) { { latestRecents.value } }

    val onFocused: (String) -> Unit = remember(report, onTileFocused, scope, listState) {
        { key ->
            report.noteFocus(key)
            report.packageName = key
            report.focusedKey = key
            report.position = latestLayout.positionOf[key] ?: report.position
            onTileFocused(key)
            // The first row of a section brings its subtitle into view too.
            val layoutNow = latestLayout
            if (key in layoutNow.titled) {
                val groupIndex = layoutNow.groupOf.getValue(key)
                scope.launch { showSectionTitle(listState, groupIndex) }
            }
        }
    }
    val latestFocused by rememberUpdatedState(focusedPackage)
    val latestCanFocus by rememberUpdatedState(focusEnabled)
    val hasTiles = layout.order.isNotEmpty()

    // The packed content changed: a list at its very top stays there (the lazy list would keep the item it showed by key,
    // and apps that arrive above it would leave the view at the end), and a restored position is applied once the content
    // reaches it. Runs after composition and before the list is measured, so there is no visible jump.
    SideEffect {
        if (memory.laidOut !== groups) {
            val first = memory.laidOut == null
            // Entering or leaving edit mode adds or removes rows: the list keeps its first visible tile where it is.
            val modeChanged = memory.wasEditing != editing
            memory.wasEditing = editing
            memory.laidOut = groups
            if (memory.restoreIndex > 0 || memory.restoreOffset > 0) {
                if (groups.size > memory.restoreIndex) {
                    listState.requestScrollToItem(memory.restoreIndex, memory.restoreOffset)
                    memory.restoreIndex = 0
                    memory.restoreOffset = 0
                }
            } else if (!first && !modeChanged && !listState.isScrollInProgress &&
                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
            ) {
                listState.requestScrollToItem(0, 0)
            }
        }
    }
    // A restored position that the content never reaches is dropped after a while, and by the user's own scrolling.
    LaunchedEffect(listState) {
        val dropped = withTimeoutOrNull(PORTRAIT_RESTORE_WINDOW_MS) {
            snapshotFlow { listState.isScrollInProgress }.first { it }
        }
        if (dropped == null || dropped) {
            memory.restoreIndex = 0
            memory.restoreOffset = 0
        }
    }

    // First arrival of tiles, with the keyboard or remote in use. Never in a touch-only session. It waits until the
    // layout stops changing, so it does not run on a partial first layout (apps still arriving).
    LaunchedEffect(layout, focusEnabled) {
        if (hasTiles && focusEnabled && !memory.initialDone && inputModeManager.inputMode != InputMode.Touch) {
            delay(PORTRAIT_FOCUS_SETTLE_MS)
            if (memory.initialDone || !latestCanFocus) return@LaunchedEffect
            memory.initialDone = true
            focusNear(latestLayout, latestFocused(), report.position, listState, requesters)
        }
    }
    // The focused tile left the layout: the nearest one takes its focus.
    LaunchedEffect(layout, focusEnabled) {
        val position = memory.refocusPosition
        if (position >= 0 && focusEnabled && inputModeManager.inputMode != InputMode.Touch) {
            memory.refocusPosition = -1
            focusNear(layout, null, position, listState, requesters)
        }
    }
    // An explicit request, applied once focus is enabled. The first value is not a request.
    LaunchedEffect(restoreFocusSignal, focusEnabled) {
        if (latestCanFocus && restoreFocusSignal != memory.appliedSignal) {
            memory.appliedSignal = restoreFocusSignal
            if (inputModeManager.inputMode != InputMode.Touch) {
                focusNear(latestLayout, latestFocused(), report.position, listState, requesters)
            }
        }
    }

    val dragEnabled = editing && onPortraitDrop != null
    SideEffect {
        drag.update(
            PortraitDragInput(
                sections = sections,
                groups = groups,
                rows = rows,
                columns = cols,
                clockCells = clockCells,
                weekCells = weekCells,
                enabled = dragEnabled && focusEnabled,
                animated = moveAnimations,
                onStart = onDragStart,
                onDrop = onPortraitDrop ?: { _, _, _ -> },
                onHold = onLongPressSelect,
            ),
        )
    }
    // Before the caller's own, which would leave the mode.
    if (drag.heldKey != null) BackHandler { drag.cancel() }
    // Clicks and long presses go through a gate only when something can block them: edit mode, or the bottom edge.
    val guard = editing || tileAnimations
    val edge = if (tileAnimations) rememberPortraitEdge(listState, memory) else null
    val blocked: (String) -> Boolean = remember(editing, edge) { { key -> editing || edge?.isHidden(key) == true } }

    CompositionLocalProvider(LocalTileCorner provides cornerRadiusDp.dp) {
        BoxWithConstraints(modifier = modifier.fillMaxSize().then(if (dragEnabled) Modifier.portraitDrag(drag) else Modifier)) {
            val width = minOf(maxWidth, PORTRAIT_MAX_WIDTH)
            val cell = (width - PORTRAIT_SIDE_MARGIN * 2 - TILE_GUTTER * (cols - 1)) / cols
            val gridWidth = cell * cols + TILE_GUTTER * (cols - 1)
            val sidePadding = ((maxWidth - gridWidth) / 2).coerceAtLeast(Dp.Hairline)
            // Space under the navigation bar that the parent did not pad: the list draws behind it. Measured, so it follows
            // what is really left of the inset. Invisible, only a measure.
            Spacer(
                Modifier
                    .windowInsetsBottomHeight(WindowInsets.navigationBars)
                    .onSizeChanged { memory.bottomInset = it.height },
            )
            val density = LocalDensity.current
            val metrics = remember(cell, sidePadding, density) {
                with(density) {
                    val gutter = TILE_GUTTER.roundToPx()
                    PortraitMetrics(
                        side = sidePadding.toPx(),
                        cell = cell.roundToPx().toFloat(),
                        pitch = (cell.roundToPx() + gutter).toFloat(),
                        gutter = gutter.toFloat(),
                        band = SECTION_TITLE_BAND.roundToPx().toFloat(),
                        trailing = SectionTrailingGap.roundToPx().toFloat(),
                    )
                }
            }
            SideEffect { drag.metrics = metrics }
            // Built in the composition that lays out the new places, so no frame shows a tile in the wrong state.
            val placed = if (edge != null) remember(edge, groups, metrics) { edge.place(groups, metrics) } else null
            if (edge != null) LaunchedEffect(edge, placed) { edge.evaluate() }
            // Slides to the new places while a tile is dragged. Nothing at all outside edit mode.
            val slides = if (editing && moveAnimations) remember { PortraitSlides() } else null
            val slideToken = if (slides != null) remember(slides, groups, metrics) { slides.update(portraitPositions(groups, metrics), metrics) } else null
            if (slides != null) LaunchedEffect(slideToken) { if (slideToken != null) slides.run() }
            val bringIntoView = remember(memory, density) {
                BottomInsetBringIntoView(memory, with(density) { PORTRAIT_FOCUS_MARGIN.toPx() })
            }
            val content = remember(
                cell, colors, requesters, report, weather, forecast, systemStats, onAppClick, onFolderClick, onLongPressSelect,
                onFocused, onClockClick, onMoreAppsClick, onWeeklyWeatherClick, onSystemClick, onWallpapersClick,
                networkProvider, recentsProvider, onNetworkClick, onRecentAppsClick, onSimpleClockClick, onCalendarClick,
                guard, blocked, drag,
            ) {
                fun gate(key: String, action: () -> Unit): () -> Unit = if (!guard) action else ({ if (!blocked(key)) action() })
                val appClick: (String) -> Unit = if (!guard) onAppClick else ({ packageName -> if (!blocked(packageName)) onAppClick(packageName) })
                val folderClick: (String, Rect) -> Unit =
                    if (!guard) onFolderClick else ({ id, bounds -> if (!blocked(FOLDER_KEY_PREFIX + id)) onFolderClick(id, bounds) })
                val recentsClick: (Rect) -> Unit =
                    if (!guard) onRecentAppsClick else ({ bounds -> if (!blocked(RecentAppsEntry.key)) onRecentAppsClick(bounds) })
                // The finger that lifted a tile owns the touch: its long press is not a menu. Hidden tiles and edit mode take none.
                val longPress: (String, Rect) -> Unit =
                    if (!guard) onLongPressSelect else ({ key, bounds -> if (!drag.ownsTouch && !blocked(key)) onLongPressSelect(key, bounds) })
                GridContent(
                    cell = cell,
                    colors = colors,
                    requesters = requesters,
                    focusReport = report,
                    edge = null,
                    motions = null,
                    entrance = null,
                    weather = weather,
                    forecast = forecast,
                    systemStats = systemStats,
                    onAppClick = appClick,
                    onFolderClick = folderClick,
                    onLongPressSelect = longPress,
                    slotsFocusable = false,
                    onSlotSelect = NoPortraitSlotSelect,
                    onSlotFocused = NoPortraitSlotFocused,
                    onTileFocused = onFocused,
                    onClockClick = gate(ClockEntry.key, onClockClick),
                    onMoreAppsClick = gate(MoreAppsEntry.key, onMoreAppsClick),
                    onWeeklyWeatherClick = gate(WeeklyWeatherEntry.key, onWeeklyWeatherClick),
                    onSystemClick = gate(SystemEntry.key, onSystemClick),
                    onWallpapersClick = gate(WallpapersEntry.key, onWallpapersClick),
                    networkState = networkProvider,
                    recentApps = recentsProvider,
                    onNetworkClick = gate(NetworkEntry.key, onNetworkClick),
                    onRecentAppsClick = recentsClick,
                    onSimpleClockClick = gate(SimpleClockEntry.key, onSimpleClockClick),
                    onCalendarClick = gate(CalendarEntry.key, onCalendarClick),
                )
            }
            val padding = remember(sidePadding) {
                PaddingValues(
                    start = sidePadding,
                    end = sidePadding,
                    top = PORTRAIT_VERTICAL_PADDING,
                    bottom = PORTRAIT_VERTICAL_PADDING,
                )
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoView) {
            // Where each group starts in the whole list, from the known heights: the bar does not depend on what is composed.
            val extent = remember(groups, metrics, density) { portraitScrollExtent(groups, metrics, density) }
            LazyColumn(
                modifier = Modifier.fillMaxSize().portraitScrollBar(listState, memory, extent),
                state = listState,
                contentPadding = padding,
                verticalArrangement = GRID_ROW_ARRANGEMENT,
            ) {
                itemsIndexed(
                    items = groups,
                    key = { _, group -> group.key },
                    contentType = { _, _ -> PORTRAIT_GROUP_CONTENT_TYPE },
                ) { _, group ->
                    // True only while the group is in the visible items; cache-window groups read false.
                    val visible by remember(listState, group.key) {
                        derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.key == group.key } }
                    }
                    CompositionLocalProvider(LocalTileVisible provides visible) {
                        PortraitGroupItem(
                            group = group,
                            cell = cell,
                            columns = cols,
                            backgrounds = backgrounds,
                            grid = content,
                            hiddenKey = drag.tile?.key,
                            edge = edge,
                            slides = slides,
                        )
                    }
                }
                // Clears the navigation bar when the parent does not pad it; zero when it already does.
                item(key = "portraitBottom", contentType = "portraitBottom") {
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
            }
            PortraitDraggedLayer(drag, content) { key -> backgrounds[key] ?: TILE_ACCENT_CYCLE.first() }
        }
    }
}

/** What the grid keeps between layouts. Plain holder, not state: only effects and the pass that sets it touch it. */
internal class PortraitMemory(firstSignal: Int) {
    var initialDone = false
    var wasEditing = false

    /** The list state whose restored position was captured, and the layout whose focus bookkeeping was done. */
    var capturedFor: Any? = null
    var indexedFor: Any? = null

    /** The signal value last applied. The first value is not a request. */
    var appliedSignal: Int = firstSignal

    /** The packed content of the last layout, to see when it changes. */
    var laidOut: List<PortraitGroup>? = null

    /** Position the list was restored to and that the content has not reached yet, or 0 when none is pending. */
    var restoreIndex = 0
    var restoreOffset = 0

    /** Height in pixels of the navigation bar inset that is still to be cleared, measured by the grid. */
    var bottomInset by mutableIntStateOf(0)

    /** Reading position of the focused tile that left the layout, or -1. */
    var refocusPosition = -1
}

/** Reading order of the tiles of a layout, and where each one is. */
private class PortraitIndex(groups: List<PortraitGroup>) {
    val order: List<String>
    val positionOf: Map<String, Int>
    val groupOf: Map<String, Int>

    /** Tiles of the first row of a section: their subtitle sits above them, in the same lazy item. */
    val titled: Set<String>

    init {
        val titledKeys = HashSet<String>()
        val keys = ArrayList<String>()
        val positions = HashMap<String, Int>()
        val owners = HashMap<String, Int>()
        groups.forEachIndexed { groupIndex, group ->
            for (tile in group.tiles) {
                if (group.title != null && tile.row == group.tiles.minOf { it.row }) titledKeys += tile.item.key
                positions[tile.item.key] = keys.size
                owners[tile.item.key] = groupIndex
                keys += tile.item.key
            }
        }
        order = keys
        positionOf = positions
        groupOf = owners
        titled = titledKeys
    }
}

/**
 * Scroll rule of the list: like the default one, but the bottom edge of the view is [PortraitMemory.bottomInset] plus
 * [margin] higher, so a focused tile ends fully above the navigation bar and its scaled outline.
 */
@OptIn(ExperimentalFoundationApi::class)
private class BottomInsetBringIntoView(private val memory: PortraitMemory, private val margin: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val end = containerSize - memory.bottomInset - margin
        val trailing = offset + size
        return when {
            offset >= 0f && trailing <= end -> 0f
            offset < 0f && trailing > end -> 0f
            abs(offset) < abs(trailing - end) -> offset
            else -> trailing - end
        }
    }
}

/**
 * After a tile of the first row of a section took focus: when its lazy item (which holds the subtitle) is cut at the top,
 * scrolls up by the cut. Waits two frames, so it comes after the scroll that the focus itself causes.
 */
private suspend fun showSectionTitle(listState: LazyListState, groupIndex: Int) {
    repeat(2) { withFrameNanos { } }
    val first = listState.firstVisibleItemIndex
    val cut = listState.firstVisibleItemScrollOffset
    if (first == groupIndex && cut > 0) {
        listState.animateScrollBy(-cut.toFloat(), tween(PORTRAIT_TITLE_SCROLL_MS, easing = LinearOutSlowInEasing))
    } else if (first > groupIndex) {
        listState.scrollToItem(groupIndex)
    }
}

/**
 * Gives focus to [key] when the layout has it, else to the tile nearest to reading [position], else to the first one.
 * Scrolls its lazy item in first when it is not on screen; a tile already on screen is only brought into view by the
 * focus itself.
 */
private suspend fun focusNear(
    layout: PortraitIndex,
    key: String?,
    position: Int,
    listState: LazyListState,
    requesters: MutableMap<String, FocusRequester>,
) {
    if (layout.order.isEmpty()) return
    val target = when {
        key != null && key in layout.groupOf -> key
        position >= 0 -> layout.order.minBy { abs(layout.positionOf.getValue(it) - position) }
        else -> layout.order.first()
    }
    val groupIndex = layout.groupOf.getValue(target)
    if (listState.layoutInfo.visibleItemsInfo.none { it.index == groupIndex }) {
        listState.scrollToItem(groupIndex)
        withTimeoutOrNull(PORTRAIT_SHOW_TIMEOUT_MS) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.any { it.index == groupIndex } }.first { it }
        }
    }
    val requester = requesters.getOrPut(target) { FocusRequester() }
    // The tile may not be attached yet: the layout info is older than the composition. Retry after the next frame.
    repeat(PORTRAIT_FOCUS_RETRIES) {
        if (runCatching { requester.requestFocus() }.getOrDefault(false)) return
        withFrameNanos { }
    }
}

/** One lazy item: the subtitle of the section (first group only) and the tiles of these rows. */
@Composable
private fun PortraitGroupItem(
    group: PortraitGroup,
    cell: Dp,
    columns: Int,
    backgrounds: Map<String, Color>,
    grid: GridContent,
    /** The tile that [PortraitDraggedLayer] draws instead: it keeps its place and is not drawn. */
    hiddenKey: String?,
    edge: PortraitEdge?,
    slides: PortraitSlides?,
) {
    val title = group.title?.let { sectionTitleOf(group.sectionId, it) }
    val titleState = if (title != null) edge?.titleOf(group.sectionId) else null
    // Free cells, only in edit mode: drawn behind the tiles, each with the bottom-edge state of its own.
    val slotReveals = remember(group, edge) {
        if (group.slots.isEmpty()) emptyList() else group.slots.map { edge?.revealOf(slotKey(group.sectionId, it.column, it.row)) }
    }
    val corner = LocalTileCorner.current
    val slotLook = if (group.slots.isEmpty()) Modifier else Modifier.portraitSlots(group, cell, title != null, slotReveals, corner)
    Layout(
        modifier = slotLook,
        content = {
            if (title != null) SectionTitle(title, state = titleState, entrance = null, slide = null)
            for (tile in group.tiles) {
                // Keyed by item key, so a tile that moves inside the group keeps its state and focus.
                key(tile.item.key) {
                    val tileKey = tile.item.key
                    val reveal = edge?.revealOf(tileKey)
                    val effects: TileEffects? = when {
                        tileKey == hiddenKey -> HiddenTileEffects
                        reveal != null || slides != null -> remember(reveal, slides, tileKey) { PortraitTileEffects(reveal, slides, tileKey) }
                        else -> null
                    }
                    GridTile(
                        item = tile.item,
                        span = tile.span,
                        rowSpan = tile.rowSpan,
                        moving = false,
                        background = backgrounds[tile.item.key] ?: TILE_ACCENT_CYCLE.first(),
                        grid = grid,
                        pieceEffects = effects,
                    )
                }
            }
        },
    ) { measurables, _ ->
        val gutter = TILE_GUTTER.roundToPx()
        val pitch = cell.roundToPx() + gutter
        val band = if (title != null) SECTION_TITLE_BAND.roundToPx() else 0
        val width = columns * pitch - gutter
        val header = if (title != null) {
            measurables.first().measure(Constraints(maxWidth = width, maxHeight = band))
        } else {
            null
        }
        val first = if (title != null) 1 else 0
        val placeables = List(group.tiles.size) { measurables[first + it].measure(Constraints()) }
        val trailing = if (group.endsSection) SectionTrailingGap.roundToPx() else 0
        layout(width, band + group.rows * pitch - gutter + trailing) {
            header?.place(0, 0)
            placeables.forEachIndexed { index, placeable ->
                val tile = group.tiles[index]
                placeable.place(x = tile.column * pitch, y = band + (tile.row - group.firstRow) * pitch)
            }
        }
    }
}

/**
 * Draws the free cells of [group] like landscape draws them in move mode ([MOVE_SLOT_FILL], [MOVE_SLOT_OUTLINE]): a flat
 * translucent square with a thin outline inside it. [reveals] has the bottom-edge state of each slot: it fades and shrinks like a
 * tile. It is read in the draw phase only. Nothing else is drawn, and slots take no focus and no taps.
 */
private fun Modifier.portraitSlots(
    group: PortraitGroup,
    cell: Dp,
    titled: Boolean,
    reveals: List<TileReveal?>,
    corner: Dp,
): Modifier = drawBehind {
    val edge = cell.roundToPx()
    val pitch = edge + TILE_GUTTER.roundToPx()
    val band = if (titled) SECTION_TITLE_BAND.roundToPx() else 0
    val line = MOVE_SLOT_OUTLINE_WIDTH.toPx()
    val stroke = Stroke(width = line)
    val radius = corner.toPx()
    group.slots.forEachIndexed { index, slot ->
        val amount = reveals.getOrNull(index)?.amount?.floatValue ?: 1f
        if (amount <= 0f) return@forEachIndexed
        val scale = TILE_EDGE_HIDDEN_SCALE + (1f - TILE_EDGE_HIDDEN_SCALE) * amount
        val size = edge * scale
        val left = slot.column * pitch + (edge - size) / 2f
        val top = band + (slot.row - group.firstRow) * pitch + (edge - size) / 2f
        // Square at radius 0: a round rect with no radius is a rect.
        drawRoundRect(
            MOVE_SLOT_FILL.copy(alpha = MOVE_SLOT_FILL.alpha * amount),
            topLeft = Offset(left, top),
            size = Size(size, size),
            cornerRadius = CornerRadius(radius * scale),
        )
        // A stroke is centered on its path, so the rect is inset by half of it to stay inside the cell.
        val outline = MOVE_SLOT_OUTLINE.copy(alpha = MOVE_SLOT_OUTLINE.alpha * amount)
        val topLeft = Offset(left + line / 2f, top + line / 2f)
        val inside = Size(size - line, size - line)
        val rounded = (radius * scale - line / 2f).coerceAtLeast(0f)
        if (rounded > 0f) {
            drawRoundRect(outline, topLeft = topLeft, size = inside, cornerRadius = CornerRadius(rounded), style = stroke)
        } else {
            drawRect(outline, topLeft = topLeft, size = inside, style = stroke)
        }
    }
}

/**
 * Heights of the portrait list, in pixels, so the scroll bar is right whatever is composed: [tops] has where each group starts
 * (the first one after the top padding) and [total] the whole content without the navigation inset, which is added when drawing.
 */
private class PortraitScrollExtent(val tops: FloatArray, val total: Float) {
    /** Pixels of content before the lazy item [index] (the bottom spacer is the one after the last group). */
    fun before(index: Int): Float = tops[index.coerceIn(0, tops.lastIndex)] - tops[0]
}

private fun portraitScrollExtent(groups: List<PortraitGroup>, m: PortraitMetrics, density: Density): PortraitScrollExtent {
    val padding = with(density) { PORTRAIT_VERTICAL_PADDING.roundToPx() }.toFloat()
    val tops = FloatArray(groups.size + 1)
    var top = padding
    groups.forEachIndexed { index, group ->
        tops[index] = top
        val band = if (group.title != null) m.band else 0f
        val trailing = if (group.endsSection) m.trailing else 0f
        top += band + group.rows * m.pitch - m.gutter + trailing + m.gutter
    }
    tops[groups.size] = top
    return PortraitScrollExtent(tops, top + padding)
}

/**
 * The thin scroll bar of the folders (R89) on the home grid (R96), at the right edge, from the top of the list to the top of
 * the navigation bar. Only when the content does not fit. The scroll state is read only while drawing, so scrolling recomposes
 * nothing, and nothing is allocated per frame. It takes no touch.
 */
private fun Modifier.portraitScrollBar(listState: LazyListState, memory: PortraitMemory, extent: PortraitScrollExtent): Modifier =
    drawWithContent {
        drawContent()
        val inset = memory.bottomInset
        val track = size.height - inset
        val total = extent.total + inset
        val range = total - size.height
        if (range <= 0f || track <= 0f) return@drawWithContent
        val width = OVERLAY_SCROLLBAR_WIDTH.toPx()
        val left = size.width - width
        drawRect(OVERLAY_SCROLLBAR_TRACK_COLOR, Offset(left, 0f), Size(width, track))
        val thumb = (track * size.height / total).coerceAtLeast(OVERLAY_SCROLLBAR_MIN_THUMB.toPx()).coerceAtMost(track)
        val scrolled = extent.before(listState.firstVisibleItemIndex) + listState.firstVisibleItemScrollOffset
        val top = (track - thumb) * (scrolled / range).coerceIn(0f, 1f)
        drawRect(OVERLAY_SCROLLBAR_THUMB_COLOR, Offset(left, top), Size(width, thumb))
    }
