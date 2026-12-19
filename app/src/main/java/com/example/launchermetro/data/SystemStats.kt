package com.example.launchermetro.data

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File

/** Device memory, and the storage partition that holds apps and user data. */
@Immutable
data class SystemStats(
    val memoryUsedBytes: Long,
    val memoryTotalBytes: Long,
    val storageUsedBytes: Long,
    val storageTotalBytes: Long,
    /** 0 when the device has no swap or it cannot be read. */
    val swapUsedBytes: Long = 0L,
    val swapTotalBytes: Long = 0L,
)

/** Cold: reads when collected and then every [SYSTEM_STATS_INTERVAL_MS], off the main thread. */
internal fun systemStatsFlow(context: Context): Flow<SystemStats> = flow {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    while (true) {
        emit(readSystemStats(activityManager))
        delay(SYSTEM_STATS_INTERVAL_MS)
    }
}.flowOn(Dispatchers.IO)

private fun readSystemStats(activityManager: ActivityManager): SystemStats {
    val memory = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
    val storage = StatFs(Environment.getDataDirectory().path)
    val (swapTotal, swapFree) = readSwapBytes()
    return SystemStats(
        memoryUsedBytes = memory.totalMem - memory.availMem,
        memoryTotalBytes = memory.totalMem,
        storageUsedBytes = storage.totalBytes - storage.availableBytes,
        storageTotalBytes = storage.totalBytes,
        swapUsedBytes = (swapTotal - swapFree).coerceAtLeast(0L),
        swapTotalBytes = swapTotal,
    )
}

/**
 * SwapTotal and SwapFree of /proc/meminfo in bytes, or (0, 0) when missing or unreadable. Stops
 * reading once both lines are found. Never throws.
 */
private fun readSwapBytes(): Pair<Long, Long> {
    var total = -1L
    var free = -1L
    try {
        File("/proc/meminfo").bufferedReader().use { reader ->
            while (total < 0 || free < 0) {
                val line = reader.readLine() ?: break
                when {
                    line.startsWith("SwapTotal:") -> total = kilobytesOf(line)
                    line.startsWith("SwapFree:") -> free = kilobytesOf(line)
                }
            }
        }
    } catch (e: Exception) {
        return 0L to 0L
    }
    return if (total > 0 && free >= 0) total to free else 0L to 0L
}

/** "SwapTotal:   1024 kB" to bytes; -1 when it cannot be parsed. */
private fun kilobytesOf(line: String): Long =
    line.substringAfter(':').trim().substringBefore(' ').toLongOrNull()?.times(1024L) ?: -1L
