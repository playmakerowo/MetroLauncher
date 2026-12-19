package com.example.launchermetro.ui.theme

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen background: [wallpaper], or the gradient at [gradientIndex] when it is null.
 *
 * It is rendered once into a bitmap of the exact size, because drawing the gradient and the paths on every
 * frame is too slow for a TV GPU. Small previews should use [suggestedWallpaper] instead.
 */
fun Modifier.rootBackground(wallpaper: SuggestedWallpaper?, gradientIndex: Int): Modifier =
    this then RootBackgroundElement(wallpaper, gradientIndex)

private data class RootBackgroundElement(
    val wallpaper: SuggestedWallpaper?,
    val gradientIndex: Int,
) : ModifierNodeElement<RootBackgroundNode>() {
    override fun create() = RootBackgroundNode(wallpaper, gradientIndex)

    // The default auto-invalidation redraws the node after an update.
    override fun update(node: RootBackgroundNode) = node.setChoice(wallpaper, gradientIndex)

    override fun InspectorInfo.inspectableProperties() {
        name = "rootBackground"
        properties["wallpaper"] = wallpaper
        properties["gradientIndex"] = gradientIndex
    }
}

private class RootBackgroundNode(
    private var wallpaper: SuggestedWallpaper?,
    private var gradientIndex: Int,
) : Modifier.Node(), DrawModifierNode {

    // Everything below belongs to preparedSize and the current choice. Main thread only.
    private var preparedSize = IntSize.Zero
    private var image: ImageBitmap? = null
    private var vector: (DrawScope.() -> Unit)? = null
    private var renderJob: Job? = null

    fun setChoice(wallpaper: SuggestedWallpaper?, gradientIndex: Int) {
        this.wallpaper = wallpaper
        this.gradientIndex = gradientIndex
        reset()
    }

    override fun onDetach() = reset()

    // The old bitmap is only dereferenced, never recycled: the render thread may still be drawing it.
    private fun reset() {
        renderJob?.cancel()
        renderJob = null
        image = null
        vector = null
        preparedSize = IntSize.Zero
    }

    override fun ContentDrawScope.draw() {
        val pixelSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
        if (pixelSize.width > 0 && pixelSize.height > 0) {
            if (pixelSize != preparedSize) {
                reset()
                preparedSize = pixelSize
                startRender(pixelSize)
            }
            val ready = image
            // Hardware bitmaps cannot be drawn on a software canvas.
            if (ready != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                drawImage(image = ready, dstSize = pixelSize, filterQuality = FilterQuality.None)
            } else {
                val drawing = vector
                    ?: backgroundDrawing(wallpaper, gradientIndex, size).also { vector = it }
                drawing()
            }
        }
        drawContent()
    }

    // Until the bitmap is ready, draw() shows the same picture as vectors, so nothing flashes.
    private fun startRender(pixelSize: IntSize) {
        val wallpaper = wallpaper
        val gradientIndex = gradientIndex
        renderJob = coroutineScope.launch {
            val rendered = withContext(Dispatchers.Default) {
                renderBackground(wallpaper, gradientIndex, pixelSize)
            }
            // Null means out of memory: keep the vector version.
            if (rendered != null) {
                image = rendered
                vector = null
                invalidateDraw()
            }
        }
    }
}

// Always builds new brushes and paths: they cache state and must not be shared between threads.
private fun backgroundDrawing(
    wallpaper: SuggestedWallpaper?,
    gradientIndex: Int,
    size: Size,
): DrawScope.() -> Unit {
    if (wallpaper != null) return suggestedWallpaperDrawing(wallpaper, size)
    val brush = newBackgroundBrush(gradientIndex)
    return { drawRect(brush) }
}

private fun renderBackground(
    wallpaper: SuggestedWallpaper?,
    gradientIndex: Int,
    pixelSize: IntSize,
): ImageBitmap? = try {
    val size = Size(pixelSize.width.toFloat(), pixelSize.height.toFloat())
    val bitmap = Bitmap.createBitmap(pixelSize.width, pixelSize.height, Bitmap.Config.ARGB_8888)
    // Opaque, so the GPU can draw it without blending.
    bitmap.setHasAlpha(false)
    CanvasDrawScope().draw(
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = Canvas(bitmap.asImageBitmap()),
        size = size,
        block = backgroundDrawing(wallpaper, gradientIndex, size),
    )
    bitmap.toHardwareIfPossible().asImageBitmap()
} catch (_: OutOfMemoryError) {
    null
}

// A hardware bitmap lives only in GPU memory. Falls back to this bitmap when there is no support.
private fun Bitmap.toHardwareIfPossible(): Bitmap {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return this
    // The platform declares copy() as non-null in some versions, but it returns null on failure.
    val hardware: Bitmap? = copy(Bitmap.Config.HARDWARE, false)
    if (hardware == null) return this
    hardware.setHasAlpha(false)
    // Safe to recycle: this copy was never drawn on screen.
    recycle()
    return hardware
}
