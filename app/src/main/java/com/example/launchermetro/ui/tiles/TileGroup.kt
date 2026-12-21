package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import com.example.launchermetro.R
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.launchermetro.data.AppEntry
import com.example.launchermetro.data.AppItem
import com.example.launchermetro.data.CalendarEntry
import com.example.launchermetro.data.ClockEntry
import com.example.launchermetro.data.DailyForecast
import com.example.launchermetro.data.FolderEntry
import com.example.launchermetro.data.LauncherItem
import com.example.launchermetro.data.MoreAppsEntry
import com.example.launchermetro.data.NetworkEntry
import com.example.launchermetro.data.NetworkState
import com.example.launchermetro.data.RecentAppsEntry
import com.example.launchermetro.data.SimpleClockEntry
import com.example.launchermetro.data.SystemEntry
import com.example.launchermetro.data.SystemStats
import com.example.launchermetro.data.WallpapersEntry
import com.example.launchermetro.data.WeatherInfo
import com.example.launchermetro.data.WeeklyWeatherEntry
import kotlinx.coroutines.flow.Flow

/** Gap added after a group that ends a section, on top of the gutter the lazy row already puts between items. */
internal val SectionTrailingGap: Dp = SECTION_GAP - TILE_GUTTER

/**
 * What every tile of the grid shares. The grid remembers one instance and replaces it only when a value changes, so
 * it is one cheap comparison for the groups and tiles. Nothing here depends on the layout.
 */
internal class GridContent(
    val cell: Dp,
    val colors: TileColors,
    val requesters: MutableMap<String, FocusRequester>,
    val focusReport: FocusReport,
    val edge: TileEdge?,
    val motions: TileMotionTracker?,
    /** Null when this process has already had its entrance. */
    val entrance: GridEntrance?,
    val weather: WeatherInfo?,
    val forecast: List<DailyForecast>,
    val systemStats: Flow<SystemStats>,
    val onAppClick: (packageName: String) -> Unit,
    val onFolderClick: (folderId: String, bounds: Rect) -> Unit,
    val onLongPressSelect: (key: String, bounds: Rect) -> Unit,
    /** Edit mode with nothing held: the free cells are focusable [SlotNode]s. Otherwise there are none. */
    val slotsFocusable: Boolean,
    val onSlotSelect: (slot: SlotTarget, bounds: Rect) -> Unit,
    val onSlotFocused: (slot: SlotTarget) -> Unit,
    val onTileFocused: (key: String) -> Unit,
    val onClockClick: () -> Unit,
    val onMoreAppsClick: () -> Unit,
    val onWeeklyWeatherClick: () -> Unit,
    val onSystemClick: () -> Unit,
    val onWallpapersClick: () -> Unit,
    val networkState: () -> NetworkState,
    val recentApps: () -> List<AppItem>,
    val onNetworkClick: () -> Unit,
    val onRecentAppsClick: (bounds: Rect) -> Unit,
    val onSimpleClockClick: () -> Unit,
    val onCalendarClick: () -> Unit,
) {
    /** The same content for tiles that only fade or slide away: nothing they do reaches the grid. See [RemovedTiles]. */
    fun inert(): GridContent = GridContent(
        cell = cell,
        colors = colors,
        requesters = HashMap(),
        focusReport = FocusReport(),
        edge = null,
        motions = null,
        entrance = null,
        weather = weather,
        forecast = forecast,
        systemStats = systemStats,
        onAppClick = onAppClick,
        onFolderClick = onFolderClick,
        onLongPressSelect = onLongPressSelect,
        slotsFocusable = false,
        onSlotSelect = onSlotSelect,
        onSlotFocused = onSlotFocused,
        onTileFocused = { },
        onClockClick = onClockClick,
        onMoreAppsClick = onMoreAppsClick,
        onWeeklyWeatherClick = onWeeklyWeatherClick,
        onSystemClick = onSystemClick,
        onWallpapersClick = onWallpapersClick,
        networkState = networkState,
        recentApps = recentApps,
        onNetworkClick = onNetworkClick,
        onRecentAppsClick = onRecentAppsClick,
        onSimpleClockClick = onSimpleClockClick,
        onCalendarClick = onCalendarClick,
    )
}

/** Width of a tile spanning [span] columns, including the gutters between them. */
private fun tileWidth(span: Int, cell: Dp): Dp = cell * span + TILE_GUTTER * (span - 1)

/** Height of a tile spanning [rowSpan] rows, including the gutters between them. */
private fun tileHeight(rowSpan: Int, cell: Dp): Dp = cell * rowSpan + TILE_GUTTER * (rowSpan - 1)

/** Draw order of a tile or its lazy item: raised while it is, or holds, the moving tile. */
private fun movingZIndex(moving: Boolean): Float = if (moving) TILE_MOVING_Z_INDEX else TILE_REST_Z_INDEX

/**
 * One lazy item: a column group of a section, with the section subtitle above it when it is the
 * section's first group. The trailing gap is added on the last group of a section. [movingKey] is the tile in move
 * mode when this group holds it, otherwise null. Skipped while its own tiles, places and slots stay the same,
 * whatever happens in other groups.
 */
@Composable
internal fun TileGroupItem(
    group: ColumnGroup,
    sectionId: String,
    title: String?,
    endsSection: Boolean,
    extraWidth: Int,
    movingKey: String?,
    /** The tile of this group that [DraggedTileLayer] draws instead, or null. */
    hiddenKey: String?,
    backgrounds: Map<String, Color>,
    grid: GridContent,
) {
    val cell = grid.cell
    val tiles = remember(group) { group.columns.flatMap { it.tiles } }
    // How far the title and the slots of the section are drawn from their place during a move. Read in layer blocks.
    val sectionSlide: (() -> Offset)? = remember(grid.motions, sectionId) {
        grid.motions?.let { motions ->
            val moveKey = sectionMoveKey(sectionId)
            ({ motions.motion?.offsetOf(moveKey) ?: Offset.Zero })
        }
    }
    // Only in move mode: one draw for the whole group, behind its tiles, in a layer of its own that slides.
    val corner = LocalTileCorner.current
    val slots = remember(group, cell, sectionSlide, corner) {
        if (group.columns.none { it.slotRows != 0 }) {
            null
        } else {
            val layer = if (sectionSlide == null) Modifier else Modifier.graphicsLayer { translationX = sectionSlide().x }
            layer.moveSlots(group.columns, cell, corner)
        }
    }
    val backdrop: (@Composable () -> Unit)? = remember(slots) { slots?.let { layer -> { Box(layer) } } }
    val slotCells = remember(group, sectionId, grid.slotsFocusable) {
        if (grid.slotsFocusable) slotsOf(group, sectionId) else emptyList()
    }
    // Read once for the group, not per slot.
    val slotDescription = if (slotCells.isEmpty()) "" else stringResource(R.string.slot_add)
    // The packer keeps the section's own name (blank until renamed), so a language change does not repack:
    // the string for a blank name is resolved here, in the group that shows it.
    val shownTitle = title?.let { sectionTitleOf(sectionId, it) }
    // Right-edge state of the title, null while the effect is off: the title is then always shown, as before.
    val titleState = if (title != null) grid.edge?.titleOf(sectionId) else null
    val titleEntrance: (() -> Float)? = remember(grid.entrance, sectionId) {
        grid.entrance?.let { entrance -> { entrance.titleAmount(sectionId) } }
    }
    SectionGroupLayout(
        title = shownTitle,
        titleState = titleState,
        titleEntrance = titleEntrance,
        titleSlide = sectionSlide,
        cell = cell,
        trailing = if (endsSection) SectionTrailingGap else 0.dp,
        extraWidth = extraWidth,
        // The moving tile is drawn above the others, so its item is raised too.
        modifier = Modifier.zIndex(movingZIndex(movingKey != null)),
    ) {
        TileCells(group = group, tiles = tiles, slots = slotCells, cell = cell, backdrop = backdrop) {
            for (tile in tiles) {
                // Keyed by item key, in one list for the whole group, so a tile that changes column or row inside
                // the group keeps its state and its focus.
                key(tile.item.key) {
                    GridTile(
                        item = tile.item,
                        span = tile.span,
                        rowSpan = tile.rowSpan,
                        moving = tile.item.key == movingKey,
                        background = backgrounds[tile.item.key] ?: TILE_ACCENT_CYCLE.first(),
                        grid = grid,
                        pieceEffects = if (tile.item.key == hiddenKey) HiddenTileEffects else null,
                    )
                }
            }
            for (slot in slotCells) key(slot.key) { SlotNode(slot, slotDescription, grid, sectionSlide) }
        }
    }
}

/**
 * Places the tiles of a group by cell. [content] emits exactly one node per entry of [tiles], in the same order, then
 * one per entry of [slots]. [backdrop], when not null, is drawn behind them at the size of the group.
 * The size is that of all the cells, empty ones included.
 */
@Composable
private fun TileCells(
    group: ColumnGroup,
    tiles: List<PlacedTile>,
    slots: List<SlotCell>,
    cell: Dp,
    backdrop: (@Composable () -> Unit)?,
    content: @Composable () -> Unit,
) {
    Layout(
        content = {
            content()
            backdrop?.invoke()
        },
    ) { measurables, _ ->
        val gutter = TILE_GUTTER.roundToPx()
        val pitch = cell.roundToPx() + gutter
        val count = tiles.size + slots.size
        val placeables = List(count) { measurables[it].measure(Constraints()) }
        val rows = group.columns.first().cellRows
        val width = group.columns.size * pitch - gutter
        val height = rows * pitch - gutter
        val behind = measurables.getOrNull(count)?.measure(Constraints.fixed(width, height))
        layout(width, height) {
            behind?.place(0, 0, zIndex = -1f)
            placeables.forEachIndexed { index, placeable ->
                if (index < tiles.size) {
                    val tile = tiles[index]
                    placeable.place(x = (tile.column - group.firstColumn) * pitch, y = tile.row * pitch)
                } else {
                    val slot = slots[index - tiles.size]
                    placeable.place(x = slot.column * pitch, y = slot.row * pitch)
                }
            }
        }
    }
}

/**
 * Free cells of a group in move mode (see [TileColumn.slotRows]): flat translucent squares, with the corners of the tiles, and a thin outline. All
 * of them are one fill and one outline path, built when the layout changes and not on every draw.
 */
private fun Modifier.moveSlots(columns: List<TileColumn>, cell: Dp, corner: Dp): Modifier = drawWithCache {
    val edge = cell.roundToPx()
    val pitch = edge + TILE_GUTTER.roundToPx()
    val line = MOVE_SLOT_OUTLINE_WIDTH.toPx()
    val radius = corner.toPx()
    val fillCorner = CornerRadius(radius)
    val outlineCorner = CornerRadius((radius - line / 2f).coerceAtLeast(0f))
    val fill = Path()
    val outline = Path()
    columns.forEachIndexed { index, column ->
        for (row in 0 until column.cellRows) {
            if (column.slotRows and (1 shl row) == 0) continue
            val left = (index * pitch).toFloat()
            val top = (row * pitch).toFloat()
            val slot = Rect(left, top, left + edge, top + edge)
            if (radius > 0f) fill.addRoundRect(RoundRect(slot, fillCorner)) else fill.addRect(slot)
            // A stroke is centered on its path, so the path is inset by half of it to stay inside the cell.
            val inside = slot.deflate(line / 2f)
            if (radius > 0f) outline.addRoundRect(RoundRect(inside, outlineCorner)) else outline.addRect(inside)
        }
    }
    val stroke = Stroke(width = line)
    onDrawBehind {
        drawPath(fill, MOVE_SLOT_FILL)
        drawPath(outline, MOVE_SLOT_OUTLINE, style = stroke)
    }
}

/**
 * One tile of the grid, of the kind that [item] needs. It gets its size but not its place, so it is skipped when it
 * only moves. UP and DOWN are handled by the grid (see [withFocusLinks]), so no focus-property requester is attached
 * here: a target in another lazy item may still be uncomposed.
 */
@Composable
internal fun GridTile(
    item: LauncherItem,
    span: Int,
    rowSpan: Int,
    moving: Boolean,
    background: Color,
    grid: GridContent,
    /** Effects of a tile that is leaving, instead of the ones of the grid (see [RemovedTiles]). */
    pieceEffects: TileEffects? = null,
) {
    val key = item.key
    val width = tileWidth(span, grid.cell)
    val height = tileHeight(rowSpan, grid.cell)
    val focusRequester = grid.requesters.getOrPut(key) { FocusRequester() }
    // Draw order is always set, so the modifier chain keeps its shape and the focus when a move starts or ends.
    val modifier = Modifier.zIndex(movingZIndex(moving))
    val reveal = grid.edge?.revealOf(key)
    val effects = pieceEffects ?: remember(reveal, grid.motions, grid.entrance, key) {
        if (reveal == null && grid.motions == null && grid.entrance == null) {
            null
        } else {
            TileEffects(reveal, grid.motions, key, grid.entrance)
        }
    }
    val onLongClick: (bounds: Rect) -> Unit = remember(key, grid.onLongPressSelect) {
        { bounds -> grid.onLongPressSelect(key, bounds) }
    }
    // A tile that goes to another lazy item is composed again there, without the focus it had here.
    DisposableEffect(key, grid.focusReport) {
        onDispose { grid.focusReport.onTileGone(key) }
    }
    CompositionLocalProvider(LocalTileEffects provides effects) {
        when (item) {
            is AppEntry -> {
                val packageName = item.app.packageName
                val onClick: () -> Unit = remember(packageName, grid.onAppClick) { { grid.onAppClick(packageName) } }
                AppTile(
                    item = item.app,
                    onHomeGrid = true,
                    width = width,
                    height = height,
                    background = background,
                    colors = grid.colors,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onFocused = grid.onTileFocused,
                    focusRequester = focusRequester,
                    moving = moving,
                    modifier = modifier,
                )
            }
            is FolderEntry -> {
                val folderId = item.folder.id
                val onClick: (Rect) -> Unit = remember(folderId, grid.onFolderClick) { { bounds -> grid.onFolderClick(folderId, bounds) } }
                FolderTile(
                    entry = item,
                    width = width,
                    height = height,
                    background = background,
                    colors = grid.colors,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onFocused = grid.onTileFocused,
                    focusRequester = focusRequester,
                    moving = moving,
                    span = span,
                    modifier = modifier,
                )
            }
            is ClockEntry -> ClockWeatherTile(
                width = width,
                height = height,
                weather = grid.weather,
                colors = grid.colors,
                onClick = grid.onClockClick,
                onLongClick = onLongClick,
                onFocused = grid.onTileFocused,
                focusRequester = focusRequester,
                moving = moving,
                modifier = modifier,
            )
            is WeeklyWeatherEntry -> WeeklyWeatherTile(
                width = width,
                height = height,
                forecast = grid.forecast,
                colors = grid.colors,
                onClick = grid.onWeeklyWeatherClick,
                onLongClick = onLongClick,
                onFocused = grid.onTileFocused,
                focusRequester = focusRequester,
                moving = moving,
                modifier = modifier,
            )
            is SystemEntry -> SystemTile(
                width = width,
                height = height,
                stats = grid.systemStats,
                colors = grid.colors,
                onClick = grid.onSystemClick,
                onLongClick = onLongClick,
                onFocused = grid.onTileFocused,
                focusRequester = focusRequester,
                moving = moving,
                modifier = modifier,
            )
            is WallpapersEntry -> WallpapersTile(
                width = width,
                height = height,
                colors = grid.colors,
                onClick = grid.onWallpapersClick,
                onLongClick = onLongClick,
                onFocused = grid.onTileFocused,
                focusRequester = focusRequester,
                moving = moving,
                modifier = modifier,
            )
            is NetworkEntry -> NetworkTile(
                width = width,
                height = height,
                state = grid.networkState,
                colors = grid.colors,
                onClick = grid.onNetworkClick,
                onLongClick = onLongClick,
                onFocused = grid.onTileFocused,
                focusRequester = focusRequester,
                moving = moving,
                modifier = modifier,
            )
            is SimpleClockEntry -> SimpleClockTile(
                width = width,
                height = height,
                colors = grid.colors,
                onClick = grid.onSimpleClockClick,
                onLongClick = onLongClick,
                onFocused = grid.onTileFocused,
                focusRequester = focusRequester,
                moving = moving,
                modifier = modifier,
            )
            is CalendarEntry -> CalendarTile(
                width = width,
                height = height,
                colors = grid.colors,
                onClick = grid.onCalendarClick,
                onLongClick = onLongClick,
                onFocused = grid.onTileFocused,
                focusRequester = focusRequester,
                moving = moving,
                modifier = modifier,
            )
            is RecentAppsEntry -> RecentAppsTile(
                width = width,
                height = height,
                recents = grid.recentApps,
                colors = grid.colors,
                onClick = grid.onRecentAppsClick,
                onLongClick = onLongClick,
                onFocused = grid.onTileFocused,
                focusRequester = focusRequester,
                moving = moving,
                modifier = modifier,
            )
            is MoreAppsEntry -> MoreAppsTile(
                width = width,
                height = height,
                colors = grid.colors,
                onClick = grid.onMoreAppsClick,
                onLongClick = onLongClick,
                onFocused = grid.onTileFocused,
                focusRequester = focusRequester,
                moving = moving,
                modifier = modifier,
            )
        }
    }
}
