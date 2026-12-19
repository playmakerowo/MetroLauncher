package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import com.example.launchermetro.data.AppItem

/** The app's banner when its tile shows it: only a wide tile, once the banner has loaded. Null otherwise. */
internal fun AppItem.tileBanner(): ImageBitmap? = if (wide) banner else null

/**
 * One flat tile in [background]: icon centered on both axes, at [TILE_ICON_SIZE_FRACTION] of
 * its height, and a one-line small label in the bottom-left corner.
 *
 * With [onHomeGrid], the tile has a slight diagonal gradient of [background] (see [tileGradient]). A wide app with
 * a loaded banner (see [tileBanner]) shows its Android TV banner instead, centered over the full tile, whole and
 * undistorted. The solid [background] fills the strips at its sides, with no gradient, so they match the banner.
 * There is no label then, because the banner has the app's name; the name stays as the content description, read
 * out on focus. The folder panel uses neither: its tiles are flat and always short.
 *
 * Focus scales slightly and draws a subtle outline (see [TileFrame]). [moving] marks the tile picked up
 * for reordering: it scales more and draws a stronger outline. [onLongClick] gets the tile's window bounds.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun AppTile(
    item: AppItem,
    width: Dp,
    height: Dp,
    background: Color,
    colors: TileColors,
    onClick: () -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: (packageName: String) -> Unit,
    focusRequester: FocusRequester? = null,
    moving: Boolean = false,
    onHomeGrid: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val banner = if (onHomeGrid) item.tileBanner() else null
    val gradient = onHomeGrid && banner == null
    val brush = remember(background, gradient) { if (gradient) tileGradient(background) else null }
    val labelColor = remember(background, gradient) {
        if (gradient) gradientLabelColor(background) else tileLabelColor(background)
    }
    val packageName = item.packageName
    val onFocus: () -> Unit = remember(packageName, onFocused) { { onFocused(packageName) } }
    TileFrame(
        width = width,
        height = height,
        background = background,
        colors = colors,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
        backgroundBrush = brush,
    ) {
        if (banner != null) {
            // The frame draws the focus outline over its content, so the banner can use the whole tile.
            Image(
                bitmap = banner,
                contentDescription = item.label,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // The icon is centered on both axes above the label band; the label sits in the bottom-left corner.
            TileIconArea(height = height) { iconSize ->
                item.icon?.let { icon ->
                    Image(
                        bitmap = icon,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
            TileLabel(text = item.label, color = labelColor)
        }
    }
}
