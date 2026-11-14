package com.dailymasterpiece.app.data.img

import com.dailymasterpiece.app.data.repo.ArtCollection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * An on-disk cache for the twelve monthly exhibitions.
 *
 * A gallery hang should already be on the wall when the reader walks in. Coil's
 * own disk cache only fills *after* a composable asks for an image, and some
 * museum CDNs send no cache headers at all, so opening a hang meant watching
 * empty frames fill in one by one. This cache downloads the shows ahead of
 * time and hands the UI a local [File] as the first candidate: entering the
 * explore tab or a collection decodes from disk, with no network round trip.
 *
 * One file per original URL (a 1024px display rendition) is shared by the
 * cards, the gallery wall and the collection grid, so a work is never fetched
 * twice just because it appears at three different sizes.
 */
class ExhibitionImageCache(
    private val directory: File,
    private val client: OkHttpClient,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {

    /** Bumped (debounced) whenever a new file lands, so open screens repaint. */
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val scheduled = ConcurrentHashMap.newKeySet<String>()
    private val ready = ConcurrentHashMap<String, File>()
    private val gate = Semaphore(PARALLEL)
    @Volatile
    private var notifyScheduled = false

    /**
     * A local file first; on any decode failure the network chain takes over.
     * The cached file is one rendition per artwork (see [CACHE_WIDTH]), shared
     * by tiles, cards and the full-screen viewer — Coil downsamples as needed.
     * [width] only sizes the network fallback for a screen that has no file yet.
     */
    fun candidates(originalUrl: String, width: Int = CACHE_WIDTH): List<Any> = buildList {
        cached(originalUrl)?.let { add(it) }
        addAll(CommonsImage.candidates(originalUrl, width))
    }

    fun cached(originalUrl: String): File? {
        val id = key(originalUrl)
        // Coil infers the MIME type from the extension, so a PNG cached as
        // ".img" would be offered to the wrong decoder. Files are named with
        // their real format; the map keeps repeat lookups to one stat each.
        ready[id]?.takeIf { it.isFile && it.length() >= MIN_IMAGE_BYTES }?.let { return it }
        // A trimmed file must not short-circuit the lookup.
        ready.remove(id)
        return EXTENSIONS.firstNotNullOfOrNull { ext ->
            File(directory, "$id$ext").takeIf { it.isFile && it.length() >= MIN_IMAGE_BYTES }
        }?.also { ready[id] = it }
    }

    /**
     * Warm [priority] first (the current show and every card's cover group),
     * then [rest]. Re-entrant and cheap: cached files and in-flight URLs are
     * skipped, so the explore tab can call it on every visit.
     */
    fun warm(priority: List<String>, rest: List<String> = emptyList()) {
        val first = priority.distinct()
        val later = (rest - first.toSet()).distinct()
        if (first.isEmpty() && later.isEmpty()) return
        // The plan can hold 360 URLs: every `cached()` is a filesystem stat,
        // so the whole scan belongs on IO, never on the calling (main) thread.
        scope.launch(io) {
            // Only schedule URLs that are neither cached nor already queued.
            // A failed download drops out of `scheduled`, so the next visit
            // retries it instead of leaving a blank frame forever.
            warmBatch(first)
            // The deep rows must never delay the visible covers: this batch
            // only starts once this month's hang and every card are on disk.
            if (later.isNotEmpty()) warmBatch(later)
            trim()
        }
    }

    private suspend fun warmBatch(urls: List<String>) {
        val fresh = urls.filter { url ->
            cached(url) == null && scheduled.add(key(url))
        }
        if (fresh.isEmpty()) return
        coroutineScope {
            fresh.forEach { url ->
                launch {
                    gate.withPermit {
                        try {
                            fetch(url)
                        } finally {
                            scheduled.remove(key(url))
                        }
                    }
                }
            }
        }
    }

    /** Warm a single hang, e.g. when its detail screen opens. */
    fun warm(collection: ArtCollection) = warm(collection.works.map { it.imageUrl })

    private suspend fun fetch(originalUrl: String) {
        val id = key(originalUrl)
        if (!inFlight.add(id)) return
        try {
            if (cached(originalUrl) != null) return
            for (url in CommonsImage.candidates(originalUrl, CACHE_WIDTH)) {
                if (withContext(io) { download(url, id) }) {
                    scheduleRevision()
                    return
                }
            }
        } catch (_: Exception) {
            // A dead host must never break the warm-up of the other works.
        } finally {
            inFlight.remove(id)
        }
    }

    /** Atomic write: Coil must never see a half-downloaded file. */
    private fun download(url: String, id: String): Boolean {
        val request = Request.Builder().url(url).header("Accept", "image/*").build()
        val tmp = File(directory, "$id.tmp")
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false
                val body = response.body
                val declared = body.contentLength()
                if (declared in 1 until MIN_IMAGE_BYTES) return false
                if (!directory.exists() && !directory.mkdirs()) return false

                var written = 0L
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { out ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            written += read
                            // Museum "originals" can be 40 MB; never cache one.
                            if (written > MAX_SINGLE_BYTES) return false
                        }
                    }
                }
                val extension = extensionOf(tmp)
                    ?: return false // an HTML error page is not an artwork
                if (written < MIN_IMAGE_BYTES) return false
                val final = File(directory, "$id$extension")
                if (!tmp.renameTo(final)) return false
                final.setLastModified(System.currentTimeMillis())
                ready[id] = final
                return true
            }
        } catch (_: Exception) {
            return false
        } finally {
            tmp.delete()
        }
    }

    /** At most one recomposition per debounce window, not one per file. */
    private fun scheduleRevision() {
        synchronized(this) {
            if (notifyScheduled) return
            notifyScheduled = true
        }
        scope.launch {
            delay(REVISION_DEBOUNCE_MS)
            notifyScheduled = false
            _revision.value = _revision.value + 1
        }
    }

    /** Keep the cache bounded; least recently warmed files go first. */
    private fun trim() {
        val files = directory.listFiles()?.filter { f ->
            f.isFile && EXTENSIONS.any { f.name.endsWith(it) }
        } ?: return
        var total = files.sumOf { it.length() }
        var count = files.size
        if (total <= MAX_TOTAL_BYTES && count <= MAX_FILES) return
        files.sortedBy { it.lastModified() }.forEach {
            if (total <= MAX_TOTAL_BYTES && count <= MAX_FILES) return
            val size = it.length()
            if (it.delete()) {
                total -= size
                count--
            }
        }
    }

    /**
     * The warm-up order. On a metered link only the covers and this month's
     * hang are downloaded; unmetered links quietly fill in the rest so any
     * exhibition the reader opens later is already on disk.
     */
    data class WarmPlan(val priority: List<String>, val rest: List<String>)

    companion object {
        // v2: the thematic rebuild ships 12 x 30 = 360 works with entirely new
        // image URLs. A fresh directory leaves the retired v1 files out of the
        // budget rather than making trim() evict the new hang to make room.
        const val CACHE_VERSION = 2
        const val CACHE_WIDTH = 1024
        /** Real extensions only: Coil derives the MIME type from the name. */
        private val EXTENSIONS = listOf(".jpg", ".png", ".webp", ".gif")
        private const val PARALLEL = 3
        private const val MIN_IMAGE_BYTES = 2048L
        private const val MAX_SINGLE_BYTES = 12L * 1024 * 1024
        // Twelve themed shows x thirty 1024px renditions plus headroom. A
        // smaller cap would evict this month's hang during the deep-row warm-up.
        private const val MAX_TOTAL_BYTES = 180L * 1024 * 1024
        private const val MAX_FILES = 420
        private const val REVISION_DEBOUNCE_MS = 300L
        private const val COVERS_PER_SHOW = 4

        /** Stable, filename-safe key. Same URL always maps to the same file. */
        fun key(url: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(url.toByteArray(Charsets.UTF_8))
            return buildString(48) {
                digest.take(24).forEach { byte ->
                    append(((byte.toInt() and 0xff) shr 4).toString(16))
                    append((byte.toInt() and 0xf).toString(16))
                }
            }
        }

        /**
         * Identify the bytes, not the URL: museum CDNs happily return an HTML
         * error page with 200 OK. The returned extension is the one used on
         * disk, so Coil gets the right MIME type and decoder.
         */
        fun extensionOf(file: File): String? {
            val head = ByteArray(12)
            val read = file.inputStream().use { it.read(head) }
            if (read < 3) return null
            return when {
                head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() && head[2] == 0xFF.toByte() -> ".jpg"
                read >= 4 && head[0] == 0x89.toByte() && head[1] == 0x50.toByte() &&
                    head[2] == 0x4E.toByte() && head[3] == 0x47.toByte() -> ".png"
                read >= 3 && head[0] == 'G'.code.toByte() && head[1] == 'I'.code.toByte() &&
                    head[2] == 'F'.code.toByte() -> ".gif"
                read >= 12 && head[0] == 'R'.code.toByte() && head[1] == 'I'.code.toByte() &&
                    head[2] == 'F'.code.toByte() && head[3] == 'F'.code.toByte() &&
                    head[8] == 'W'.code.toByte() && head[9] == 'E'.code.toByte() &&
                    head[10] == 'B'.code.toByte() && head[11] == 'P'.code.toByte() -> ".webp"
                else -> null
            }
        }

        /** Kept for callers that only need a yes/no answer. */
        fun looksLikeImage(file: File): Boolean = extensionOf(file) != null

        fun plan(
            collections: List<ArtCollection>,
            month: Int,
            metered: Boolean = false
        ): WarmPlan {
            val current = collections.firstOrNull { it.month == month }
            // Covers use a spread of works, so every card shows several
            // periods of its theme instead of four near-identical thumbnails.
            val covers = collections.flatMap { coverUrls(it.works.map { w -> w.imageUrl }) }
            val priority = ((current?.works?.map { it.imageUrl } ?: emptyList()) + covers).distinct()
            if (metered) return WarmPlan(priority, emptyList())
            val all = collections.flatMap { it.works.map { w -> w.imageUrl } }
            return WarmPlan(priority, all - priority.toSet())
        }

        /** Deterministic spread across the hang; every themed show has 30 works. */
        fun coverUrls(urls: List<String>, count: Int = COVERS_PER_SHOW): List<String> {
            if (urls.isEmpty()) return emptyList()
            if (urls.size <= count) return urls
            return (0 until count).map { i ->
                urls[(i * (urls.size - 1) / (count - 1))]
            }.distinct()
        }
    }
}
