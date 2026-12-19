package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import com.example.launchermetro.data.AppItem
import com.example.launchermetro.data.FolderEntry

/**
 * One folder tile in [background] (the translucent [FOLDER_BACKGROUND] for every folder), with the slight
 * [tileGradient]. Its first
 * apps are drawn as small square mini-tiles (dominant color, centered icon) in at most [FOLDER_MAX_ROWS]
 * rows, centered on the tile, at the icon size so they stay above the bottom-left label. The folder name
 * is a one-line white label in the bottom-left corner. [span] is the tile width in columns: a long folder shows more apps.
 * Focus and move behave as in [AppTile]. Click calls [onClick] with the tile's window bounds; the caller opens the folder.
 * [onFocused] gets the item key. [onLongClick] gets the tile's window bounds.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun FolderTile(
    entry: FolderEntry,
    width: Dp,
    height: Dp,
    background: Color,
    colors: TileColors,
    onClick: (bounds: Rect) -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: (key: String) -> Unit,
    focusRequester: FocusRequester? = null,
    moving: Boolean = false,
    span: Int = SHORT_TILE_SPAN,
    modifier: Modifier = Modifier,
) {
    // Mini-tile slots are computed once per apps list, not on every recomposition. Apps without a
    // dominant color use the default accent, never the translucent folder background.
    val layout = remember(entry.apps, span) { folderMiniLayout(entry.apps, span, TILE_ACCENT_CYCLE.first()) }
    val key = entry.key
    val title = folderTitle(entry.folder)
    val onFocus: () -> Unit = remember(key, onFocused) { { onFocused(key) } }
    TileFrame(
        width = width,
        height = height,
        background = background,
        colors = colors,
        onClick = NoTileClick,
        onClickBounds = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
        backgroundBrush = remember(background) { tileGradient(background) },
    ) {
        // Square region the size of an app icon, so the mini-tiles stay above the label band.
        TileIconArea(height = height) { region ->
            FolderMiniGrid(layout = layout, gridWidth = region, gridHeight = region)
        }
        TileLabel(text = title, color = FOLDER_LABEL_COLOR)
    }
}

/** One mini-tile: the app's icon and fill color, with the fallback already applied. */
internal class FolderMiniSlot(val icon: ImageBitmap?, val color: Color)

/** Mini-tile grid: [columns] x [rows] cells, filled row by row from [slots]. */
internal class FolderMiniLayout(val columns: Int, val rows: Int, val slots: List<FolderMiniSlot>)

/**
 * Layout for the first apps of a folder tile. Shows [FOLDER_MAX_ICONS_SHORT] apps for a short folder
 * and [FOLDER_MAX_ICONS_LONG] for a long one, with the column cap for that span.
 * Columns = ceil(shown / [FOLDER_MAX_ROWS]), capped, so there are never more than [FOLDER_MAX_ROWS] rows.
 */
internal fun folderMiniLayout(apps: List<AppItem>, span: Int, fallback: Color): FolderMiniLayout {
    val isLong = span > SHORT_TILE_SPAN
    val maxIcons = if (isLong) FOLDER_MAX_ICONS_LONG else FOLDER_MAX_ICONS_SHORT
    val maxColumns = if (isLong) FOLDER_MAX_COLUMNS_LONG else FOLDER_MAX_COLUMNS_SHORT
    val shown = minOf(apps.size, maxIcons)
    if (shown == 0) return FolderMiniLayout(columns = 0, rows = 0, slots = emptyList())
    val columns = ((shown + FOLDER_MAX_ROWS - 1) / FOLDER_MAX_ROWS).coerceAtMost(maxColumns)
    val rows = (shown + columns - 1) / columns
    val slots = List(shown) { index ->
        val app = apps[index]
        FolderMiniSlot(icon = app.icon, color = app.dominantColor?.let { Color(it) } ?: fallback)
    }
    return FolderMiniLayout(columns = columns, rows = rows, slots = slots)
}

/** Lays the mini-tiles out in [layout], as large as possible inside [gridWidth] x [gridHeight] without overlap. */
@Composable
private fun FolderMiniGrid(layout: FolderMiniLayout, gridWidth: Dp, gridHeight: Dp) {
    if (layout.rows == 0) return
    val gap = FOLDER_MINI_TILE_GAP
    val byWidth = (gridWidth - gap * (layout.columns - 1)) / layout.columns
    val byHeight = (gridHeight - gap * (layout.rows - 1)) / layout.rows
    val mini = minOf(byWidth, byHeight)
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        for (row in 0 until layout.rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (column in 0 until layout.columns) {
                    val index = row * layout.columns + column
                    if (index < layout.slots.size) {
                        FolderMiniTile(slot = layout.slots[index], size = mini)
                    } else {
                        Spacer(Modifier.size(mini))
                    }
                }
            }
        }
    }
}

/** Flat square mini-tile in the app's color, with its icon centered at [FOLDER_MINI_ICON_FRACTION]. */
@Composable
private fun FolderMiniTile(slot: FolderMiniSlot, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .background(slot.color, RectangleShape),
        contentAlignment = Alignment.Center,
    ) {
        slot.icon?.let { icon ->
            Image(
                bitmap = icon,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(size * FOLDER_MINI_ICON_FRACTION),
            )
        }
    }
}
