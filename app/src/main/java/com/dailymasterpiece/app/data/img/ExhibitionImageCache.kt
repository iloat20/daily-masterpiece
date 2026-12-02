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
 * time and hands the UI a local [File] as the first candidate.
 *
 * Two deliberate limits keep the cache cheap:
 * - Only a 640px "wall" rendition is stored, not the high-resolution master.
 *   Cards and grid tiles never need more; the zoom viewer and the download
 *   action still request a large rendition from the network on demand.
 * - Pre-warming runs on unmetered networks only. On mobile data the plan is
 *   remembered but no bytes are fetched; an unmetered network resumes it.
 *
 * One file per original URL is shared by the cards, the gallery wall and the
 * collection grid, so a work is never fetched twice just because it appears
 * at three different sizes.
 */
class ExhibitionImageCache(
    private val directory: File,
    private val client: OkHttpClient,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** 256px covers shipped in the APK; see [BundledCovers]. */
    private val covers: BundledCovers = BundledCovers.EMPTY,
    /** The rendition stored on disk; exhibitions use 640, daily frames 960. */
    private val cacheWidth: Int = CACHE_WIDTH,
    /** Upper bounds for [trim]; a daily cache holds fewer, larger frames. */
    private val maxTotalBytes: Long = MAX_TOTAL_BYTES,
    private val maxFiles: Int = MAX_FILES,
    /** Owned folder under cacheDir, used to prune only this cache's old versions. */
    private val cacheRoot: String = "exhibitions"
) {

    /** Why a hang may still be blank: a metered link holds the warm-up. */
    data class Status(
        val metered: Boolean = true,
        val cached: Int = 0,
        val total: Int = 0
    ) {
        val pending: Int get() = (total - cached).coerceAtLeast(0)
        val paused: Boolean get() = metered && pending > 0
    }

    /** Bumped (debounced) whenever a new file lands, so open screens repaint. */
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    /** Volatile: the download loop checks it once per 16 KB chunk. */
    @Volatile
    private var metered = true

    // Every URL the app has asked to warm, in priority order. Remembered
    // across network changes so Wi-Fi resumes exactly where data left off.
    private val desired = LinkedHashSet<String>()
    private val lock = Any()

    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val scheduled = ConcurrentHashMap.newKeySet<String>()
    private val ready = ConcurrentHashMap<String, File>()
    // Misses are cached until the cache revision moves. Without this, every
    // recomposition during a warm-up re-stats four missing extensions on the
    // composition thread; a file landing bumps _revision and re-arms the probe.
    private val absent = ConcurrentHashMap<String, Int>()
    private val gate = Semaphore(PARALLEL)
    @Volatile
    private var notifyScheduled = false

    init {
        // v3 stores smaller renditions; retire v1/v2 instead of leaving
        // ~100 MB of obsolete 1024px files behind in cacheDir.
        scope.launch(io) {
            pruneOldVersions()
            cleanTmp()
        }
    }

    /**
     * A local file first; on any decode failure the network chain takes over.
     * [width] only sizes the network fallback for a screen that has no file
     * yet — it is intentionally larger than the file kept on disk.
     */
    fun candidates(originalUrl: String, width: Int = FALLBACK_WIDTH): List<Any> = buildList {
        cached(originalUrl)?.let { add(it) }
        addAll(CommonsImage.candidates(originalUrl, width))
    }

    /**
     * The bundled 256px cover for this url, if it is one of the twelve shows'
     * cover spread. Painted under the real rendition, not instead of it.
     */
    fun cover(originalUrl: String): String? = covers.of(originalUrl)

    fun cached(originalUrl: String): File? {
        val id = key(originalUrl)
        // Coil infers the MIME type from the extension, so a PNG cached as
        // ".img" would be offered to the wrong decoder. Files are named with
        // their real format; the map keeps repeat lookups to one stat each.
        ready[id]?.takeIf { it.isFile && it.length() >= MIN_IMAGE_BYTES }?.let {
            absent.remove(id)
            return it
        }
        // A trimmed file must not short-circuit the lookup.
        ready.remove(id)
        val revision = _revision.value
        if (absent[id] == revision) return null
        val found = EXTENSIONS.firstNotNullOfOrNull { ext ->
            File(directory, "$id$ext").takeIf { it.isFile && it.length() >= MIN_IMAGE_BYTES }
        }
        if (found != null) {
            ready[id] = found
            absent.remove(id)
            return found
        }
        absent[id] = revision
        return null
    }

    /**
     * Warm [priority] first (this month's hang and every card's cover group),
     * then [rest]. Re-entrant and cheap: cached files and in-flight URLs are
     * skipped. On a metered link the plan is only remembered — [setMetered]
     * replays it when an unmetered network appears.
     */
    fun warm(priority: List<String>, rest: List<String> = emptyList()) {
        val first = priority.distinct()
        val later = (rest - first.toSet()).distinct()
        if (first.isEmpty() && later.isEmpty()) return
        synchronized(lock) {
            desired.addAll(first)
            desired.addAll(later)
        }
        refreshStatus()
        if (metered) return
        launchWarm(first, later)
    }

    /** Warm a single hang, e.g. when its detail screen opens. */
    fun warm(collection: ArtCollection) = warm(collection.works.map { it.imageUrl })

    /**
     * Driven by a ConnectivityManager callback. Unknown/metered links pause
     * the warm-up (in-flight reads stop at their next chunk); an unmetered
     * link replays the whole remembered plan. Repeated calls are cheap.
     */
    fun setMetered(value: Boolean) {
        if (metered == value) return
        metered = value
        _status.value = _status.value.copy(metered = value)
        refreshStatus()
        if (!value) {
            val snapshot = synchronized(lock) { desired.toList() }
            launchWarm(snapshot, emptyList())
        }
    }

    private fun launchWarm(first: List<String>, later: List<String>) {
        // The plan can hold ~600 URLs: every `cached()` is a filesystem stat,
        // so the whole scan belongs on IO, never on the calling (main) thread.
        scope.launch(io) {
            warmBatch(first)
            // The deep rows must never delay the visible covers: this batch
            // only starts once this month's hang and every card are on disk.
            if (later.isNotEmpty()) warmBatch(later)
            trim()
        }
    }

    private suspend fun warmBatch(urls: List<String>) {
        if (metered || urls.isEmpty()) return
        val fresh = urls.filter { url ->
            !metered && cached(url) == null && scheduled.add(key(url))
        }
        // A failed download drops out of `scheduled`, so the next visit
        // retries it instead of leaving a blank frame forever.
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

    private suspend fun fetch(originalUrl: String) {
        if (metered) return
        val id = key(originalUrl)
        if (!inFlight.add(id)) return
        try {
            if (metered || cached(originalUrl) != null) return
            // Prefer the disk-sized rendition; keep the ordinary candidate
            // chain behind it in case a CDN rejects that particular size.
            val urls = (listOf(CommonsImage.cacheUrl(originalUrl, cacheWidth)) +
                CommonsImage.candidates(originalUrl, cacheWidth)).distinct()
            for (url in urls) {
                if (metered) return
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
                            // Wi-Fi lost mid-download: stop at this chunk.
                            // At most one buffer of mobile data is spent.
                            if (metered) return false
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            written += read
                            // A museum "original" can be 16 MB; never cache one.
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
                absent.remove(id)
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
            refreshStatus()
        }
    }

    /** Counting hundreds of files must stay off the main thread. */
    private fun refreshStatus() {
        scope.launch(io) {
            val snapshot = synchronized(lock) { desired.toList() }
            val done = snapshot.count { cached(it) != null }
            _status.value = Status(metered = metered, cached = done, total = snapshot.size)
        }
    }

    /** Keep the cache bounded; least recently warmed files go first. */
    private fun trim() {
        val files = directory.listFiles()?.filter { f ->
            f.isFile && EXTENSIONS.any { f.name.endsWith(it) }
        } ?: return
        var total = files.sumOf { it.length() }
        var count = files.size
        if (total <= maxTotalBytes && count <= maxFiles) return
        files.sortedBy { it.lastModified() }.forEach {
            if (total <= maxTotalBytes && count <= maxFiles) return
            val size = it.length()
            if (it.delete()) {
                total -= size
                count--
            }
        }
    }

    /** A killed process leaves `.tmp` behind; trim() only counts real images. */
    private fun cleanTmp() {
        runCatching {
            directory.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".tmp") }
                ?.forEach { runCatching { it.delete() } }
        }
    }

    /** Only version folders inside our own cache root are eligible. */
    private fun pruneOldVersions() {
        val root = directory.parentFile ?: return
        if (root.name != cacheRoot) return
        runCatching {
            root.listFiles()
                ?.filter { f ->
                    f.isDirectory && VERSION_FOLDER.matches(f.name) && f.name != directory.name
                }
                ?.forEach { f -> runCatching { f.deleteRecursively() } }
        }
    }

    /** The warm-up order. The network decision lives in [setMetered], not here. */
    data class WarmPlan(val priority: List<String>, val rest: List<String>)

    companion object {
        // v3: 640px wall renditions instead of 1024px. A fresh folder also
        // retires the larger v1/v2 files so the smaller budget is real.
        const val CACHE_VERSION = 3
        /** Size of the file kept on disk — enough for a wall or a grid tile. */
        const val CACHE_WIDTH = 640
        /** Size asked from the network when no cached file exists yet. */
        const val FALLBACK_WIDTH = 800
        /** Rough per-work size at CACHE_WIDTH, for the Wi-Fi notice. */
        const val AVG_CACHE_KB = 180
        private val VERSION_FOLDER = Regex("v\\d+")
        /** Real extensions only: Coil derives the MIME type from the name. */
        private val EXTENSIONS = listOf(".jpg", ".png", ".webp", ".gif")
        private const val PARALLEL = 3
        private const val MIN_IMAGE_BYTES = 2048L
        private const val MAX_SINGLE_BYTES = 4L * 1024 * 1024
        // 598 works at ~170 KB each ≈ 100 MB. 140 MB leaves headroom for the
        // CDNs that do not honour a width (Cleveland's fixed _web.jpg) and for
        // a dataset that grows again — exhibitions no longer have a quota, so
        // the count follows the themes rather than a fixed 12 x 30.
        private const val MAX_TOTAL_BYTES = 140L * 1024 * 1024
        private const val MAX_FILES = 700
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

        /**
         * This month's whole hang plus every card's cover group first, then
         * the rest of the year. Always complete: on mobile data the cache
         * remembers this plan and simply does not execute it.
         */
        fun plan(collections: List<ArtCollection>, month: Int): WarmPlan {
            val current = collections.firstOrNull { it.month == month }
            // Covers use a spread of works, so every card shows several
            // periods of its theme instead of four near-identical thumbnails.
            val covers = collections.flatMap { coverUrls(it.works.map { w -> w.imageUrl }) }
            val priority = ((current?.works?.map { it.imageUrl } ?: emptyList()) + covers).distinct()
            val all = collections.flatMap { it.works.map { w -> w.imageUrl } }
            return WarmPlan(priority, all - priority.toSet())
        }

        /** Deterministic spread across the hang, whatever size the show is. */
        fun coverUrls(urls: List<String>, count: Int = COVERS_PER_SHOW): List<String> {
            if (urls.isEmpty()) return emptyList()
            if (urls.size <= count) return urls
            return (0 until count).map { i ->
                urls[(i * (urls.size - 1) / (count - 1))]
            }.distinct()
        }
    }
}
