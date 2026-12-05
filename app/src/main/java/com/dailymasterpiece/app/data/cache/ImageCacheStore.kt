package com.dailymasterpiece.app.data.cache

import android.content.Context
import coil3.SingletonImageLoader
import com.dailymasterpiece.app.ImageWarm
import com.dailymasterpiece.app.data.img.DailyImageCache
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Telegram's Data & Storage screen separates rebuildable media cache from
 * offline content. This app does the same: only exhibition walls and Coil's
 * image cache are disposable; favorites, history, settings, the daily offline
 * set and the widget copy are never touched by "clear cache".
 */
class ImageCacheStore(
    private val context: Context,
    private val exhibition: ExhibitionImageCache
) {
    data class Usage(
        val exhibitionBytes: Long = 0,
        val coilBytes: Long = 0,
        val dailyBytes: Long = 0,
        val widgetBytes: Long = 0
    ) {
        val disposableBytes: Long get() = exhibitionBytes + coilBytes
        val totalBytes: Long get() = disposableBytes + dailyBytes + widgetBytes
    }

    suspend fun usage(): Usage = withContext(Dispatchers.IO) {
        Usage(
            exhibitionBytes = exhibition.sizeBytes(),
            coilBytes = runCatching { SingletonImageLoader.get(context).diskCache?.size ?: 0L }.getOrDefault(0L),
            dailyBytes = dirBytes(DailyImageCache.directory(context)),
            widgetBytes = dirBytes(File(context.noBackupFilesDir, "widget"))
        )
    }

    suspend fun clearDisposable(): Long = withContext(Dispatchers.IO) {
        val before = usage()
        exhibition.clear()
        // The wall files are gone; let the next app start queue today's
        // warm-up again instead of treating the day as already done.
        ImageWarm.forgetToday(context)
        try {
            SingletonImageLoader.get(context).let { loader ->
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
        } catch (_: Exception) {
        }
        val after = usage()
        (before.disposableBytes - after.disposableBytes).coerceAtLeast(0L)
    }

    private fun dirBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return runCatching { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
    }
}
