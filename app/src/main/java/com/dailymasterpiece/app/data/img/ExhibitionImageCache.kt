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
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
class ExhibitionImageCache( private val directory: File, private val client: OkHttpClient, private val scope: CoroutineScope, private val io: CoroutineDispatcher = Dispatchers.IO,
    private val covers: BundledCovers = BundledCovers.EMPTY, private val cacheWidth: Int = CACHE_WIDTH, private val maxTotalBytes: Long = MAX_TOTAL_BYTES, private val maxFiles: Int = MAX_FILES,
    private val cacheRoot: String = "exhibitions", private val clock: Clock = Clock.systemDefaultZone()
) {
    data class Status( val metered: Boolean = true, val cached: Int = 0, val total: Int = 0
    ) {
        val pending: Int get() = (total - cached).coerceAtLeast(0)
        val paused: Boolean get() = metered && pending > 0 }
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()
    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()
    @Volatile
    private var metered = true
    @Volatile
    private var indexed = false
    @Volatile
    private var clearGeneration = 0
    private val desired = LinkedHashSet<String>()
    private val lock = Any()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val scheduled = ConcurrentHashMap.newKeySet<String>()
    private val ready = ConcurrentHashMap<String, File>()
    // 负缓存（未命中）。FIFO 有序、容量受 [ABSENT_CAP] 限制；所有访问走 [lock]。
    private val absent = LinkedHashMap<String, Int>()
    private val gate = Semaphore(PARALLEL)
    @Volatile
    private var notifyScheduled = false
    @Volatile
    private var statusScheduled = false
    private var statusGeneration = 0
    init {
        scope.launch(io) {
            indexExisting()
            cleanTmp()
            pruneOldVersions() } }
    private fun indexExisting() {
        val files = directory.listFiles().orEmpty()
        for (file in files) {
            if (!file.isFile) continue
            val name = file.name
            val dot = name.lastIndexOf('.')
            if (dot <= 0 || name.substring(dot) !in EXTENSIONS) continue
            if (file.length() < MIN_IMAGE_BYTES) continue
            ready[name.substring(0, dot)] = file }
        indexed = true }
    fun candidates(originalUrl: String, width: Int = FALLBACK_WIDTH): List<Any> = buildList {
        cached(originalUrl)?.let { add(it) }
        addAll(CommonsImage.candidates(originalUrl, width)) }
    fun cover(originalUrl: String): String? = covers.of(originalUrl)
    fun cached(originalUrl: String): File? {
        val id = key(originalUrl)
        ready[id]?.takeIf { it.isFile && it.length() >= MIN_IMAGE_BYTES }?.let {
            synchronized(lock) { absent.remove(id) }
            return it }
        ready.remove(id)
        val revision = _revision.value
        if (synchronized(lock) { absent[id] == revision }) return null
        if (indexed) {
            markAbsent(id, revision)
            return null }
        val found = EXTENSIONS.firstNotNullOfOrNull { ext ->
            File(directory, "$id$ext").takeIf { it.isFile && it.length() >= MIN_IMAGE_BYTES } }
        if (found != null) {
            ready[id] = found
            synchronized(lock) { absent.remove(id) }
            return found }
        markAbsent(id, revision)
        return null }
    /** 记录一次未命中；超出 [ABSENT_CAP] 时按插入顺序淘汰最旧的负缓存项。 */
    private fun markAbsent(id: String, revision: Int) = synchronized(lock) {
        putBoundedFIFO(absent, id, revision, ABSENT_CAP)
    }
    fun warm(priority: List<String>, rest: List<String> = emptyList()) {
        val first = priority.distinct()
        val later = (rest - first.toSet()).distinct()
        if (first.isEmpty() && later.isEmpty()) return
        synchronized(lock) {
            desired.addAll(first)
            desired.addAll(later) }
        refreshStatus()
        if (metered) return
        launchWarm(first, later) }
    suspend fun warmAndWait(priority: List<String>, rest: List<String> = emptyList()): Boolean {
        val first = priority.distinct()
        val later = (rest - first.toSet()).distinct()
        if (first.isEmpty() && later.isEmpty()) return true
        synchronized(lock) {
            desired.addAll(first)
            desired.addAll(later) }
        refreshStatus()
        if (metered) return false
        warmBatch(first)
        if (later.isNotEmpty()) warmBatch(later)
        trim()
        // If the link became metered mid-run, the batch stopped early; do not
        // let the caller record the day as warmed.
        return !metered }
    fun warm(collection: ArtCollection) = warm(collection.works.map { it.imageUrl })
    fun sizeBytes(): Long = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    /** Drops only the rebuildable wall cache; the desired plan is cleared so a later Wi-Fi pass can rebuild it. */
    fun clear() {
        clearGeneration++
        synchronized(lock) {
            desired.clear()
            ready.clear()
            absent.clear()
            scheduled.clear()
            inFlight.clear() }
        indexed = true
        try {
            directory.deleteRecursively()
            directory.mkdirs()
        } catch (_: Exception) {
            // A cache directory we cannot delete is still a valid empty cache:
            // `ready`/`absent` were cleared above, so nothing stale is served.
        }
        _revision.value = _revision.value + 1
        _status.value = Status(metered = metered)
        // A coalesced pass may still be in flight with the pre-clear plan, so
        // bump the generation: that pass sees the mismatch and drops its result.
        // The pass itself is re-armed unconditionally — otherwise a still-running
        // one would swallow this call and the cleared status would never refresh.
        val generation = synchronized(this) { ++statusGeneration }
        scope.launch(io) { runStatusPass(generation) } }
    fun setMetered(value: Boolean) {
        if (metered == value) return
        metered = value
        _status.value = _status.value.copy(metered = value)
        refreshStatus()
        if (!value) {
            val snapshot = synchronized(lock) { desired.toList() }
            launchWarm(snapshot, emptyList()) } }
    private fun launchWarm(first: List<String>, later: List<String>) {
        scope.launch(io) {
            warmBatch(first)
            if (later.isNotEmpty()) warmBatch(later)
            trim() } }
    private suspend fun warmBatch(urls: List<String>) {
        if (metered || urls.isEmpty()) return
        val fresh = urls.filter { url ->
            !metered && cached(url) == null && scheduled.add(key(url)) }
        if (fresh.isEmpty()) return
        coroutineScope {
            fresh.forEach { url ->
                launch {
                    val id = key(url)
                    // The permit is released by the job's completion handler, not by
                    // a `finally` inside the body: a child cancelled before it ever
                    // starts never runs its body, so a `finally` would leave the key
                    // in `scheduled` forever and that image would never warm again.
                    coroutineContext.job.invokeOnCompletion { scheduled.remove(id) }
                    gate.withPermit { fetch(url) } } } } }
    private suspend fun fetch(originalUrl: String) {
        if (metered) return
        val generation = clearGeneration
        val id = key(originalUrl)
        if (!inFlight.add(id)) return
        try {
            if (generation != clearGeneration || metered || cached(originalUrl) != null) return
            val urls = (listOf(CommonsImage.cacheUrl(originalUrl, cacheWidth)) + CommonsImage.candidates(originalUrl, cacheWidth)).distinct()
            for (url in urls) {
                if (generation != clearGeneration || metered) return
                if (withContext(io) { download(url, id, generation) }) {
                    scheduleRevision()
                    return } }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally {
            inFlight.remove(id) } }
    private fun download(url: String, id: String, generation: Int): Boolean {
        if (generation != clearGeneration) return false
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
                            if (generation != clearGeneration || metered) return false
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            written += read
                            if (written > MAX_SINGLE_BYTES) return false } } }
                val extension = extensionOf(tmp) ?: return false
                if (written < MIN_IMAGE_BYTES) return false
                if (generation != clearGeneration) return false
                val final = File(directory, "$id$extension")
                if (!tmp.renameTo(final)) return false
                if (generation != clearGeneration) {
                    final.delete()
                    return false }
                final.setLastModified(clock.millis())
                ready[id] = final
                synchronized(lock) { absent.remove(id) }
                return true }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return false
        } finally {
            tmp.delete() } }
    private fun scheduleRevision() {
        synchronized(this) {
            if (notifyScheduled) return
            notifyScheduled = true }
        scope.launch {
            delay(REVISION_DEBOUNCE_MS)
            notifyScheduled = false
            _revision.value = _revision.value + 1
            refreshStatus() } }
    private fun refreshStatus() {
        // A status pass stats every desired URL, so coalesce bursts: warm() and
        // setMetered() can both fire in the same frame (and the network callback
        // can flip repeatedly while a link settles), and stacking passes on the
        // IO dispatcher only makes the UI read a stale count later.
        val generation = synchronized(this) {
            if (statusScheduled) return
            statusScheduled = true
            statusGeneration }
        scope.launch(io) { runStatusPass(generation) } }
    private suspend fun runStatusPass(generation: Int) {
        try {
            val snapshot = synchronized(lock) { desired.toList() }
            val done = snapshot.count { cached(it) != null }
            val current = synchronized(this) { statusGeneration }
            if (current == generation) {
                _status.value = Status(metered = metered, cached = done, total = snapshot.size) }
        } finally {
            synchronized(this) { statusScheduled = false } } }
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
                count-- } } }
    private fun cleanTmp() {
        try {
            directory.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".tmp") }
                ?.forEach { it.delete() }
        } catch (_: Exception) {
            // Leftover .tmp files are bounded by the next trim(); never fatal.
        } }
    private fun pruneOldVersions() {
        val root = directory.parentFile ?: return
        if (root.name != cacheRoot) return
        try {
            root.listFiles()
                ?.filter { f ->
                    f.isDirectory && VERSION_FOLDER.matches(f.name) && f.name != directory.name }
                ?.forEach { f -> f.deleteRecursively() }
        } catch (_: Exception) {
            // Old-version folders only cost disk; a later pass retries.
        } }
    data class WarmPlan(val priority: List<String>, val rest: List<String>)
    companion object {
        /**
         * 负缓存条目上限。未命中记录只在成功命中或 `clear()` 时删除，长会话会单调增长；
         * 512 与 ready/scheduled 同量级（磁盘文件上限 [MAX_FILES] = 700），超限 FIFO 淘汰最旧。
         */
        internal const val ABSENT_CAP = 512

        /**
         * 纯函数：向 FIFO 有序映射写入一条。容量已满且键为新键时淘汰最旧项。
         * @return 被淘汰的键；本次未淘汰返回 null。
         */
        internal fun <V> putBoundedFIFO(map: LinkedHashMap<String, V>, key: String, value: V, max: Int): String? {
            val fresh = !map.containsKey(key)
            var evicted: String? = null
            if (fresh) {
                while (map.size >= max) {
                    val oldest = map.keys.iterator().next()
                    map.remove(oldest)
                    evicted = oldest
                }
            }
            map[key] = value
            return evicted
        }

        const val CACHE_VERSION = 3
        const val CACHE_WIDTH = 640
        const val FALLBACK_WIDTH = 800
        const val AVG_CACHE_KB = 180
        private val VERSION_FOLDER = Regex("v\\d+")
        private val EXTENSIONS = listOf(".jpg", ".png", ".webp", ".gif")
        private const val PARALLEL = 3
        private const val MIN_IMAGE_BYTES = 2048L
        private const val MAX_SINGLE_BYTES = 4L * 1024 * 1024
        private const val MAX_TOTAL_BYTES = 140L * 1024 * 1024
        private const val MAX_FILES = 700
        private const val REVISION_DEBOUNCE_MS = 300L
        private const val COVERS_PER_SHOW = 4
        fun key(url: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
            return buildString(48) {
                digest.take(24).forEach { byte ->
                    append(((byte.toInt() and 0xff) shr 4).toString(16))
                    append((byte.toInt() and 0xf).toString(16)) } } }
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
                else -> null } }
        fun looksLikeImage(file: File): Boolean = extensionOf(file) != null
        fun plan(collections: List<ArtCollection>, month: Int): WarmPlan {
            val current = collections.firstOrNull { it.month == month }
            val covers = collections.flatMap { coverUrls(it.works.map { w -> w.imageUrl }) }
            val priority = ((current?.works?.map { it.imageUrl } ?: emptyList()) + covers).distinct()
            val all = collections.flatMap { it.works.map { w -> w.imageUrl } }
            return WarmPlan(priority, all - priority.toSet()) }
        fun coverUrls(urls: List<String>, count: Int = COVERS_PER_SHOW): List<String> {
            if (urls.isEmpty()) return emptyList()
            if (urls.size <= count) return urls
            return (0 until count).map { i ->
                urls[(i * (urls.size - 1) / (count - 1))]
            }.distinct() } } }
