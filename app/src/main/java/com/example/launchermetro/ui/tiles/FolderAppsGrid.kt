package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.example.launchermetro.data.AppItem

private const val FOLDER_APP_CONTENT_TYPE = "folderApp"

/** Hoisted: the grid is always [FOLDER_APPS_COLUMNS] cells wide. */
private val FolderAppsCells = GridCells.Fixed(FOLDER_APPS_COLUMNS)

private val NoFocus: (packageName: String) -> Unit = {}

/**
 * Open folder panel: the folder's apps as app-style tiles (dominant color, centered icon, label
 * bottom-left, focus scale and outline). The panel is [FOLDER_APPS_COLUMNS] cells wide. It shows up to
 * 4 apps in one row and up to 8 in two rows, then scrolls vertically, following D-pad focus.
 *
 * [firstItemFocus] is attached to the app [focusPackage], or to the first app when that is null or not in
 * [apps]. The grid opens scrolled to that app, and scrolls to it when it changes, before the next layout, so it
 * is composed by the time the caller's effects run. The user can still scroll it away later. Request it only
 * while [apps] is not empty: an unattached requester throws when focus is requested.
 *
 * [onAppLongClick] gets the app and its tile's window bounds. Releasing OK after a long press does not click.
 * [upFocus], when set, is the target of UP from the first row (the caller's exit button); the caller must
 * attach it.
 */
@Composable
fun FolderAppsGrid(
    apps: List<AppItem>,
    onAppClick: (packageName: String) -> Unit,
    onAppLongClick: (packageName: String, bounds: Rect) -> Unit,
    firstItemFocus: FocusRequester,
    focusPackage: String? = null,
    upFocus: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    // Dominant color per app, or the default accent, computed once per apps list.
    val backgrounds: List<Color> = remember(apps) {
        apps.map { app -> app.dominantColor?.let { Color(it) } ?: TILE_ACCENT_CYCLE.first() }
    }
    // UP from the first row goes to [upFocus] (the panel's exit button). One modifier, shared by every
    // first-row item. It is the outermost modifier of the tile, so it applies to the tile's focus target.
    val firstRowModifier: Modifier = remember(upFocus) {
        if (upFocus == null) Modifier else Modifier.focusProperties { up = upFocus }
    }
    val focusIndex = remember(apps, focusPackage) {
        apps.indexOfFirst { it.packageName == focusPackage }.coerceAtLeast(0)
    }
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = focusIndex)
    // Not a LaunchedEffect: this runs before the layout of the same frame, so the app is composed, with the
    // requester attached, before any coroutine of the caller can request focus.
    DisposableEffect(apps.getOrNull(focusIndex)?.packageName) {
        if (apps.isNotEmpty() && !gridState.willShow(focusIndex, apps)) gridState.requestScrollToItem(focusIndex)
        onDispose {}
    }
    val height = if (apps.size > FOLDER_APPS_COLUMNS) FOLDER_APPS_HEIGHT_TWO_ROWS else FOLDER_APPS_HEIGHT_ONE_ROW
    LazyVerticalGrid(
        columns = FolderAppsCells,
        modifier = modifier.size(FOLDER_APPS_WIDTH, height),
        state = gridState,
        contentPadding = FOLDER_APPS_CONTENT_PADDING,
        horizontalArrangement = FOLDER_APPS_ARRANGEMENT,
        verticalArrangement = FOLDER_APPS_ARRANGEMENT,
    ) {
        itemsIndexed(
            items = apps,
            key = { _, app -> app.packageName },
            contentType = { _, _ -> FOLDER_APP_CONTENT_TYPE },
        ) { index, app ->
            val packageName = app.packageName
            val onClick: () -> Unit = remember(packageName, onAppClick) { { onAppClick(packageName) } }
            val onLongClick: (bounds: Rect) -> Unit = remember(packageName, onAppLongClick) {
                { bounds -> onAppLongClick(packageName, bounds) }
            }
            AppTile(
                item = app,
                width = FOLDER_APPS_CELL_SIZE,
                height = FOLDER_APPS_CELL_SIZE,
                background = backgrounds[index],
                colors = DefaultTileColors,
                onClick = onClick,
                onLongClick = onLongClick,
                onFocused = NoFocus,
                focusRequester = if (index == focusIndex) firstItemFocus else null,
                modifier = if (index < FOLDER_APPS_COLUMNS) firstRowModifier else Modifier,
            )
        }
    }
}

/**
 * True when the app at [index] of [apps] is on screen in the next layout without scrolling. [apps] can be newer than
 * the last layout: the grid then keeps its first visible app in the first row, or its index when that app is gone.
 */
private fun LazyGridState.willShow(index: Int, apps: List<AppItem>): Boolean {
    val visible = layoutInfo.visibleItemsInfo
    val row = index / FOLDER_APPS_COLUMNS
    // Nothing laid out yet: the grid starts at its first visible index.
    if (visible.isEmpty()) return row == firstVisibleItemIndex / FOLDER_APPS_COLUMNS
    val first = visible.first()
    val moved = apps.indexOfFirst { it.packageName == first.key }
    val firstRow = (if (moved >= 0) moved else first.index) / FOLDER_APPS_COLUMNS
    return row in firstRow..firstRow + visible.last().row - first.row
}
