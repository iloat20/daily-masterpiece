package com.dailymasterpiece.app.data.img
import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient
import java.io.File
class DailyImageCache( directory: File, client: OkHttpClient, scope: CoroutineScope, io: CoroutineDispatcher = Dispatchers.IO
) {
    private val store = ExhibitionImageCache( directory = directory, client = client, scope = scope, io = io, covers = BundledCovers.EMPTY, cacheWidth = CACHE_WIDTH, maxTotalBytes = MAX_TOTAL_BYTES, maxFiles = MAX_FILES,
        cacheRoot = "daily" )
    val revision: StateFlow<Int> get() = store.revision
    fun candidates(originalUrl: String, width: Int = FALLBACK_WIDTH): List<Any> = store.candidates(originalUrl, width)
    fun cached(originalUrl: String): File? = store.cached(originalUrl)
    fun warm(priority: List<String>, rest: List<String> = emptyList()) = store.warm(priority, rest)
    suspend fun warmAndWait(priority: List<String>, rest: List<String> = emptyList()): Boolean = store.warmAndWait(priority, rest)
    fun warm(url: String) = store.warm(listOf(url))
    fun setMetered(value: Boolean) = store.setMetered(value)
    companion object {
        const val CACHE_VERSION = 1
        const val CACHE_WIDTH = 960
        const val FALLBACK_WIDTH = 1080
        private const val MAX_TOTAL_BYTES = 140L * 1024 * 1024
        private const val MAX_FILES = 400
        private val EXTENSIONS = listOf(".jpg", ".png", ".webp", ".gif")
        private const val MIN_IMAGE_BYTES = 2048L
        fun key(url: String): String = ExhibitionImageCache.key(url)
        fun directory(context: Context): File = File(context.noBackupFilesDir, "daily/v$CACHE_VERSION")
        fun cachedFile(context: Context, url: String): File? {
            val dir = directory(context)
            val id = key(url)
            return EXTENSIONS.firstNotNullOfOrNull { extension ->
                File(dir, "$id$extension").takeIf {
                    it.isFile && it.length() >= MIN_IMAGE_BYTES } } } } }
