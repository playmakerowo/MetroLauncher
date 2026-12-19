package com.example.launchermetro.data

import android.graphics.Bitmap
import android.graphics.Color

/** 4 bits per channel: 16 x 16 x 16 buckets. */
private const val BUCKET_COUNT = 1 shl 12

/**
 * Most frequent color of [bitmap] after filtering, or null when fewer than
 * [DOMINANT_MIN_SAMPLE_PERCENT] of its pixels survive. Pixels are quantized to 4 bits per
 * channel; the result is the average RGB of the winning bucket with alpha 255.
 * Runs CPU work over every pixel, so call it off the main thread.
 */
internal fun dominantColor(bitmap: Bitmap): Int? {
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

    val counts = IntArray(BUCKET_COUNT)
    val sumR = IntArray(BUCKET_COUNT)
    val sumG = IntArray(BUCKET_COUNT)
    val sumB = IntArray(BUCKET_COUNT)
    var kept = 0

    for (pixel in pixels) {
        if (pixel ushr 24 < DOMINANT_MIN_ALPHA) continue
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        if (minOf(r, g, b) > DOMINANT_NEAR_WHITE_MIN_CHANNEL) continue
        if (maxOf(r, g, b) < DOMINANT_NEAR_BLACK_MAX_CHANNEL) continue
        val bucket = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
        counts[bucket]++
        sumR[bucket] += r
        sumG[bucket] += g
        sumB[bucket] += b
        kept++
    }

    if (kept * 100 < pixels.size * DOMINANT_MIN_SAMPLE_PERCENT) return null

    var best = -1
    for (bucket in 0 until BUCKET_COUNT) {
        if (counts[bucket] > 0 && (best < 0 || counts[bucket] > counts[best])) best = bucket
    }
    if (best < 0) return null

    val n = counts[best]
    return Color.argb(255, sumR[best] / n, sumG[best] / n, sumB[best] / n)
}
