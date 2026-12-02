package com.dailymasterpiece.app.data.img

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient
import java.io.File

/**
 * The daily painting's own disk cache.
 *
 * Coil's built-in disk cache only fills after a composable asks for an image
 * and honours the CDN's cache headers; several museum hosts answer with
 * `no-store`, so the same painting was re-fetched on every visit and a phone
 * with no signal painted an empty frame. This cache downloads the 365 daily
 * pictures ahead of time (Wi-Fi only), stores a 960px JPEG, and hands the UI
 * that file as its first candidate.
 *
 * The size is a deliberate compromise: 960px fills the 440dp wall on a 1080p
 * phone, while 640px (the exhibition width) would visibly soften the one
 * picture the app is built around. The zoom viewer and the download button
 * still ask the museum for a larger rendition on demand, so the cache never
 * carries a 16 MB master.
 */
class DailyImageCache(
    directory: File,
    client: OkHttpClient,
    scope: CoroutineScope,
    io: CoroutineDispatcher = Dispatchers.IO
) {
    private val store = ExhibitionImageCache(
        directory = directory,
        client = client,
        scope = scope,
        io = io,
        // A daily cache has no bundled covers: its 365 frames are the content.
        covers = BundledCovers.EMPTY,
        cacheWidth = CACHE_WIDTH,
        maxTotalBytes = MAX_TOTAL_BYTES,
        maxFiles = MAX_FILES,
        cacheRoot = "daily"
    )

    /** Bumped when a file lands, so an open Today screen repaints from disk. */
    val revision: StateFlow<Int> get() = store.revision

    /**
     * A local file first, then the ordinary network chain. [width] is only
     * the fallback size; the file itself is [CACHE_WIDTH].
     */
    fun candidates(originalUrl: String, width: Int = FALLBACK_WIDTH): List<Any> =
        store.candidates(originalUrl, width)

    fun cached(originalUrl: String): File? = store.cached(originalUrl)

    fun warm(priority: List<String>, rest: List<String> = emptyList()) =
        store.warm(priority, rest)

    /** Warm one painting, e.g. the one currently on the wall. */
    fun warm(url: String) = store.warm(listOf(url))

    fun setMetered(value: Boolean) = store.setMetered(value)

    companion object {
        const val CACHE_VERSION = 1
        /** Enough for the 440dp framed picture on a 1080p screen. */
        const val CACHE_WIDTH = 960
        const val FALLBACK_WIDTH = 1080
        // 365 daily frames at ~200–300 KB ≈ 75–110 MB. 140 MB leaves headroom
        // for Cleveland's fixed _web.jpg (no arbitrary width) and for a seed
        // that grows before the next release.
        private const val MAX_TOTAL_BYTES = 140L * 1024 * 1024
        private const val MAX_FILES = 400

        /** Same real formats the exhibition cache writes. */
        private val EXTENSIONS = listOf(".jpg", ".png", ".webp", ".gif")
        private const val MIN_IMAGE_BYTES = 2048L

        fun key(url: String): String = ExhibitionImageCache.key(url)

        /** The one canonical location; the container and the widget both use it. */
        fun directory(context: Context): File =
            File(context.noBackupFilesDir, "daily/v$CACHE_VERSION")

        /**
         * The persistent frame for [url], or null when the daily cache has
         * never downloaded it.
         *
         * This is the widget's disk-only hand-off: the home-screen panel can
         * share the exact file the Today screen is already showing, so it
         * neither repeats the museum request nor goes blank when the system
         * reclaims `cacheDir`. It deliberately does not need an instance of
         * the cache or a network client.
         */
        fun cachedFile(context: Context, url: String): File? {
            val dir = directory(context)
            val id = key(url)
            return EXTENSIONS.firstNotNullOfOrNull { extension ->
                File(dir, "$id$extension").takeIf {
                    it.isFile && it.length() >= MIN_IMAGE_BYTES
                }
            }
        }
    }
}
