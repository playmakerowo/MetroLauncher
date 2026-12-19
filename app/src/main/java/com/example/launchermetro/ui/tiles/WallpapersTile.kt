package com.example.launchermetro.ui.tiles

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.example.launchermetro.data.WallpapersEntry
import com.example.launchermetro.R
import com.example.launchermetro.ui.theme.SuggestedWallpaper
import com.example.launchermetro.ui.theme.suggestedWallpaper
import com.example.launchermetro.ui.theme.suggestedWallpaperDrawing
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext


/**
 * [wallpaper] drawn once into a bitmap of [pixels], or null when the size is empty or there is no memory for it.
 * Safe off the main thread: [suggestedWallpaperDrawing] builds its own paths and brush.
 */
private fun renderWallpaper(wallpaper: SuggestedWallpaper, pixels: IntSize, density: Density): ImageBitmap? {
    if (pixels.width <= 0 || pixels.height <= 0) return null
    return try {
        val bitmap = Bitmap.createBitmap(pixels.width, pixels.height, Bitmap.Config.ARGB_8888)
        // Opaque, so the GPU can draw it without blending.
        bitmap.setHasAlpha(false)
        val image = bitmap.asImageBitmap()
        val size = Size(pixels.width.toFloat(), pixels.height.toFloat())
        CanvasDrawScope().draw(
            density = density,
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(image),
            size = size,
            block = suggestedWallpaperDrawing(wallpaper, size),
        )
        image.prepareToDraw()
        image
    } catch (_: OutOfMemoryError) {
        null
    }
}

/**
 * Long wallpapers tile (2 cells). Shows a suggested wallpaper as its picture, drawn by code into a bitmap of the
 * tile's size off the main thread (see [renderWallpaper]), because its many paths are too slow to draw on every
 * frame. Until the first bitmap is ready the same picture is drawn as vectors, so the tile never starts empty. The
 * label "Fondos" is in the bottom-left corner on a flat translucent dark strip, so it reads over any picture.
 * The picture changes to the next one at most once a minute, without animation, and only while the
 * lifecycle is at least STARTED. Only this tile recomposes on a change. Focus, move and long press work as
 * in [TileFrame].
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun WallpapersTile(
    width: Dp,
    height: Dp,
    colors: TileColors,
    onClick: () -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: (key: String) -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    val key = WallpapersEntry.key
    val onFocus: () -> Unit = remember(key, onFocused) { { onFocused(key) } }
    val wallpapers = SuggestedWallpaper.entries
    val title = stringResource(R.string.block_wallpapers)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val visible = LocalTileVisible.current
    // Goes on with the same picture when it is composed again (moved to another group, or fading out).
    var index by remember { mutableStateOf(lastIndex) }
    // Rotates only while on screen and started: a tile composed ahead of the screen runs no timer.
    LaunchedEffect(lifecycle, visible) {
        if (visible) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(WALLPAPER_ROTATE_MS)
                    index = (index + 1) % wallpapers.size
                    lastIndex = index
                }
            }
        }
    }
    val wallpaper = wallpapers[index]
    val density = LocalDensity.current
    val pixels = with(density) { IntSize(width.roundToPx(), height.roundToPx()) }
    // The old picture stays until the new one is ready. It is only dereferenced then, never recycled: the render
    // thread may still be drawing it. Null before the first one, and without memory for one: drawn as vectors.
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(wallpaper, pixels, density, visible) {
        // Not rendered while off screen; the old picture (or the vector drawing) stays until it is visible.
        if (!visible) return@LaunchedEffect
        picture = withContext(Dispatchers.Default) { renderWallpaper(wallpaper, pixels, density) }
    }
    TileFrame(
        width = width,
        height = height,
        background = WALLPAPERS_TILE_BACKGROUND,
        colors = colors,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
    ) {
        val ready = picture
        Box(
            modifier = Modifier.fillMaxSize().then(
                if (ready != null) {
                    Modifier.drawBehind {
                        drawImage(
                            image = ready,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            filterQuality = FilterQuality.Low,
                        )
                    }
                } else {
                    Modifier.suggestedWallpaper(wallpaper)
                },
            ),
        )
        Text(
            text = title,
            color = Color.White,
            style = TILE_LABEL_STYLE,
            textAlign = TextAlign.Start,
            maxLines = TILE_LABEL_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                // Padding before the background: the strip covers the padded label box, and only that.
                .padding(horizontal = TILE_LABEL_PADDING_HORIZONTAL, vertical = TILE_LABEL_PADDING_VERTICAL)
                .background(WALLPAPER_LABEL_STRIP),
        )
    }
}

/** Picture last shown by the tile. Main thread only. */
private var lastIndex = 0
