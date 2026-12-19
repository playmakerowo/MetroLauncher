package com.example.launchermetro.data

import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap

/** A loaded Android TV banner and its edge color. [NONE] means the app has no usable banner. */
internal class LoadedBanner(val banner: ImageBitmap?, val color: Int?) {
    companion object {
        val NONE = LoadedBanner(null, null)
    }
}

/**
 * Loads the banner of the launcher activity, else of the application. Returns [LoadedBanner.NONE]
 * when there is none or it cannot be rendered. The resource ids are checked first because
 * loadBanner may return a default image. Runs CPU and IO work: call it off the main thread.
 */
internal fun loadAppBanner(packageManager: PackageManager, info: ResolveInfo): LoadedBanner {
    val activity = info.activityInfo
    val packageName = activity.packageName
    return try {
        val drawable = bannerDrawable(packageManager, packageName, activity.banner, activity.applicationInfo)
            ?: bannerDrawable(
                packageManager,
                packageName,
                activity.applicationInfo.banner,
                activity.applicationInfo,
            )
        if (drawable == null) {
            LoadedBanner.NONE
        } else {
            val bitmap = renderBanner(drawable)
            val color = bannerEdgeColor(bitmap)
            bitmap.prepareToDraw()
            LoadedBanner(bitmap.asImageBitmap(), color)
        }
    } catch (e: RuntimeException) {
        Log.w(LOG_TAG, "Banner render failed for $packageName", e)
        LoadedBanner.NONE
    } catch (e: OutOfMemoryError) {
        Log.w(LOG_TAG, "Banner too large for $packageName", e)
        LoadedBanner.NONE
    }
}

private fun bannerDrawable(
    packageManager: PackageManager,
    packageName: String,
    resId: Int,
    appInfo: android.content.pm.ApplicationInfo,
): Drawable? = if (resId == 0) null else packageManager.getDrawable(packageName, resId, appInfo)

/**
 * Draws the whole drawable into a software bitmap that fits [BANNER_MAX_WIDTH_PX] x
 * [BANNER_MAX_HEIGHT_PX], keeping the aspect ratio. It is not scaled above its own size, unless
 * it has no intrinsic size, then it fills the maximum.
 */
private fun renderBanner(drawable: Drawable): Bitmap {
    val intrinsicW = drawable.intrinsicWidth
    val intrinsicH = drawable.intrinsicHeight
    val width: Int
    val height: Int
    if (intrinsicW > 0 && intrinsicH > 0) {
        val scale = minOf(
            1f,
            BANNER_MAX_WIDTH_PX.toFloat() / intrinsicW,
            BANNER_MAX_HEIGHT_PX.toFloat() / intrinsicH,
        )
        width = Math.round(intrinsicW * scale).coerceAtLeast(1)
        height = Math.round(intrinsicH * scale).coerceAtLeast(1)
    } else {
        width = BANNER_MAX_WIDTH_PX
        height = BANNER_MAX_HEIGHT_PX
    }
    val bitmap = createBitmap(width, height)
    drawable.setBounds(0, 0, width, height)
    drawable.draw(Canvas(bitmap))
    return bitmap
}

/**
 * Most common opaque color of the outer [BANNER_EDGE_COLUMNS] pixel columns on both sides, white
 * and black included, or null when fewer than [BANNER_EDGE_MIN_OPAQUE_PERCENT] of those pixels are
 * opaque. Quantized to 4 bits per channel; the result is the average of the winning bucket.
 */
internal fun bannerEdgeColor(bitmap: Bitmap): Int? {
    val width = bitmap.width
    val height = bitmap.height
    val edge = BANNER_EDGE_COLUMNS.coerceAtMost((width / 2).coerceAtLeast(1))
    val columns = if (width >= edge * 2) (0 until edge) + (width - edge until width) else (0 until width)
    val counts = IntArray(1 shl 12)
    val sumR = LongArray(1 shl 12)
    val sumG = LongArray(1 shl 12)
    val sumB = LongArray(1 shl 12)
    val column = IntArray(height)
    var opaque = 0
    var total = 0
    for (x in columns) {
        bitmap.getPixels(column, 0, 1, x, 0, 1, height)
        for (pixel in column) {
            total++
            if (pixel ushr 24 < BANNER_EDGE_MIN_ALPHA) continue
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val bucket = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
            counts[bucket]++
            sumR[bucket] += r.toLong()
            sumG[bucket] += g.toLong()
            sumB[bucket] += b.toLong()
            opaque++
        }
    }
    if (total == 0 || opaque * 100 < total * BANNER_EDGE_MIN_OPAQUE_PERCENT) return null
    var best = 0
    for (bucket in counts.indices) if (counts[bucket] > counts[best]) best = bucket
    val n = counts[best]
    if (n == 0) return null
    return (0xFF shl 24) or
        ((sumR[best] / n).toInt() shl 16) or
        ((sumG[best] / n).toInt() shl 8) or
        (sumB[best] / n).toInt()
}
