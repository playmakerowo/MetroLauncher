package com.example.launchermetro.ui.tiles

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.example.launchermetro.R
import com.example.launchermetro.data.AppItem
import com.example.launchermetro.data.RecentAppsEntry

/**
 * Recent apps block (2x1): up to [RECENT_APPS_MAX_ICONS] small icons in a row, the already loaded ones, with the
 * title "Recientes" in the label corner. With none, the text "Sin apps recientes". [recents] is a provider read
 * inside this tile only, so a new list recomposes this tile and no other. Translucent like the folders, white text.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun RecentAppsTile(
    width: Dp,
    height: Dp,
    recents: () -> List<AppItem>,
    colors: TileColors,
    onClick: (bounds: Rect) -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: (key: String) -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    val key = RecentAppsEntry.key
    val onFocus: () -> Unit = remember(key, onFocused) { { onFocused(key) } }
    val apps = recents()
    val title = stringResource(R.string.recent_apps_title)
    val emptyText = stringResource(R.string.recent_apps_empty)
    TileFrame(
        width = width,
        height = height,
        background = RECENT_APPS_BACKGROUND,
        colors = colors,
        onClick = NoTileClick,
        onClickBounds = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
        backgroundBrush = remember { tileGradient(RECENT_APPS_BACKGROUND) },
    ) {
        FixedFontScale {
            val inset = height * BLOCK_INSET_FRACTION
            val gap = height * RECENT_GAP_FRACTION
            val bottom = TILE_LABEL_BAND + ICON_LABEL_GAP
            val content = Modifier
                .fillMaxSize()
                .padding(start = TILE_LABEL_PADDING_HORIZONTAL, top = inset, end = inset, bottom = bottom)
            if (apps.isEmpty()) {
                Box(modifier = content, contentAlignment = Alignment.CenterStart) {
                    // Wraps on two lines at most and ends with an ellipsis, so a long translation stays inside.
                    Text(
                        text = emptyText,
                        color = FOLDER_LABEL_COLOR,
                        style = TextStyle(
                            fontFamily = TILE_LABEL_FONT_FAMILY,
                            fontSize = (height.value * RECENT_EMPTY_TEXT_FRACTION).sp,
                            lineHeight = (height.value * RECENT_EMPTY_TEXT_FRACTION).sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        maxLines = RECENT_EMPTY_MAX_LINES,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                // The icon is a square that fits both the free height and the width left for the full row of icons.
                val free = width - TILE_LABEL_PADDING_HORIZONTAL - inset
                val byWidth = (free - gap * (RECENT_APPS_MAX_ICONS - 1)) / RECENT_APPS_MAX_ICONS
                val iconSize = minOf(byWidth, height - inset - bottom).coerceAtLeast(0.dp)
                Row(
                    modifier = content,
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (index in 0 until minOf(apps.size, RECENT_APPS_MAX_ICONS)) {
                        val icon = apps[index].icon
                        if (icon != null) {
                            Image(
                                bitmap = icon,
                                contentDescription = apps[index].label,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(iconSize),
                            )
                        } else {
                            Box(modifier = Modifier.size(iconSize))
                        }
                    }
                }
            }
            TileLabel(text = title, color = FOLDER_LABEL_COLOR)
        }
    }
}
