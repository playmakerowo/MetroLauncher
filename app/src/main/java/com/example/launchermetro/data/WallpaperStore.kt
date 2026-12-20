package com.example.launchermetro.data

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.roundToInt

/**
 * The user's wallpaper image. The picked image is copied into filesDir at display size, so no
 * persistent URI permission is needed. All work runs on [Dispatchers.IO], one operation at a time.
 */
class WallpaperStore(context: Context) {

    private val appContext = context.applicationContext
    private val mutex = Mutex()

    private val _wallpaper = MutableStateFlow<ImageBitmap?>(null)

    /** Current wallpaper, or null to use the color gradient. */
    val wallpaper: StateFlow<ImageBitmap?> = _wallpaper.asStateFlow()

    /** Loads the saved wallpaper, if there is one and nothing is loaded yet. */
    suspend fun load(): Unit = exclusiveOnIo<Unit> {
        val file = wallpaperFile()
        if (_wallpaper.value != null || !file.exists()) return@exclusiveOnIo
        try {
            val bitmap = BitmapFactory.decodeFile(file.path)
            if (bitmap == null) {
                Log.w(WALLPAPER_LOG_TAG, "Saved wallpaper could not be decoded")
            } else {
                publish(bitmap)
            }
        } catch (e: OutOfMemoryError) {
            Log.w(WALLPAPER_LOG_TAG, "Not enough memory for the saved wallpaper", e)
        }
    }

    /**
     * Copies the image at [uri], cropped (centered) and scaled to the landscape display size, then
     * saves and publishes it. Returns false and keeps the current wallpaper if that fails.
     */
    suspend fun setFromUri(uri: Uri): Boolean = exclusiveOnIo {
        try {
            val bitmap = decodeForDisplay(uri)
            currentCoroutineContext().ensureActive()
            save(bitmap)
            publish(bitmap)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Broad on purpose: a content provider can throw any RuntimeException at the caller.
            Log.w(WALLPAPER_LOG_TAG, "Wallpaper could not be set", e)
            false
        } catch (e: OutOfMemoryError) {
            Log.w(WALLPAPER_LOG_TAG, "Wallpaper image is too large", e)
            false
        }
    }

    /** Removes the wallpaper, so the color gradient is used again. */
    suspend fun clear(): Unit = exclusiveOnIo<Unit> {
        val file = wallpaperFile()
        if (file.exists() && !file.delete()) {
            Log.w(WALLPAPER_LOG_TAG, "Saved wallpaper could not be deleted")
        }
        _wallpaper.value = null
    }

    private suspend fun <T> exclusiveOnIo(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { mutex.withLock { block() } }

    private fun wallpaperFile() = File(appContext.filesDir, WALLPAPER_FILE_NAME)

    /** The replaced bitmap is not recycled: the UI may still be drawing it. */
    private fun publish(bitmap: Bitmap) {
        bitmap.prepareToDraw()
        _wallpaper.value = bitmap.asImageBitmap()
    }

    private suspend fun decodeForDisplay(uri: Uri): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Not a readable image")
        currentCoroutineContext().ensureActive()

        val orientation = readOrientation(uri)
        val metrics = appContext.resources.displayMetrics
        val displayWidth = maxOf(metrics.widthPixels, metrics.heightPixels)
        val displayHeight = minOf(metrics.widthPixels, metrics.heightPixels)
        // Phones rotate: keep the whole image, scaled so its short side is a square-ish size, and
        // let the drawing crop it per orientation. Android TV keeps the landscape crop.
        val isTv = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val keepWhole = !isTv
        // Target size in the stored image's axes, before rotation.
        val swapsAxes = orientation in AXIS_SWAPPING_ORIENTATIONS
        val squareSide = displayHeight * 3 / 2
        val targetWidth = if (keepWhole) squareSide else if (swapsAxes) displayHeight else displayWidth
        val targetHeight = if (keepWhole) squareSide else if (swapsAxes) displayWidth else displayHeight

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, targetWidth, targetHeight)
        }
        val decoded = openStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Image could not be decoded")
        currentCoroutineContext().ensureActive()

        val result = cropScaleAndRotate(decoded, targetWidth, targetHeight, orientation, keepWhole)
        if (result !== decoded) decoded.recycle()
        // JPEG has no alpha. Match what load() will show after a restart.
        result.setHasAlpha(false)
        return result
    }

    private fun openStream(uri: Uri) =
        appContext.contentResolver.openInputStream(uri) ?: throw IOException("No stream for image")

    /** Formats without EXIF, or with broken EXIF, count as not rotated. */
    private fun readOrientation(uri: Uri): Int = try {
        openStream(uri).use {
            ExifInterface(it).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }
    } catch (e: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    } catch (e: RuntimeException) {
        ExifInterface.ORIENTATION_NORMAL
    }

    /**
     * Largest power of two that still covers the target. Goes further for extreme aspect ratios
     * (e.g. panoramas), where covering the target would decode far more pixels than are shown.
     */
    private fun sampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
        val maxPixels = targetWidth.toLong() * targetHeight * WALLPAPER_MAX_DECODE_RATIO
        var sample = 1
        while (
            (width / (sample * 2) >= targetWidth && height / (sample * 2) >= targetHeight) ||
            (width / sample).toLong() * (height / sample) > maxPixels
        ) {
            sample *= 2
        }
        return sample
    }

    /** Center-crops to the target aspect ratio and scales down to the target. Never upscales. */
    private fun cropScaleAndRotate(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        orientation: Int,
        keepWhole: Boolean = false,
    ): Bitmap {
        val coverScale = maxOf(
            targetWidth.toFloat() / source.width,
            targetHeight.toFloat() / source.height,
        )
        val cropWidth = if (keepWhole) source.width else
            (targetWidth / coverScale).roundToInt().coerceIn(1, source.width)
        val cropHeight = if (keepWhole) source.height else
            (targetHeight / coverScale).roundToInt().coerceIn(1, source.height)
        val matrix = Matrix()
        if (coverScale < 1f) matrix.setScale(coverScale, coverScale)
        matrix.postOrientation(orientation)
        return Bitmap.createBitmap(
            source,
            (source.width - cropWidth) / 2,
            (source.height - cropHeight) / 2,
            cropWidth,
            cropHeight,
            matrix,
            true,
        )
    }

    private fun Matrix.postOrientation(orientation: Int) {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                postRotate(90f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                postRotate(270f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
        }
    }

    /** Writes a temp file and renames it, so a failed write never damages the saved wallpaper. */
    private fun save(bitmap: Bitmap) {
        val temp = File(appContext.filesDir, WALLPAPER_TEMP_FILE_NAME)
        try {
            FileOutputStream(temp).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, WALLPAPER_JPEG_QUALITY, out)) {
                    throw IOException("Wallpaper could not be encoded")
                }
                out.fd.sync()
            }
            if (!temp.renameTo(wallpaperFile())) throw IOException("Wallpaper could not be saved")
        } finally {
            // Does nothing after a successful rename.
            temp.delete()
        }
    }

    private companion object {
        val AXIS_SWAPPING_ORIENTATIONS = setOf(
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSVERSE,
            ExifInterface.ORIENTATION_ROTATE_270,
        )
    }
}
