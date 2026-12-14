package com.dailymasterpiece.app.widget
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import androidx.core.graphics.scale
import com.dailymasterpiece.app.appClock
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.img.DailyImageCache
import com.dailymasterpiece.app.data.net.NetModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt
internal const val WIDGET_RENDER_VERSION = 12
private const val WIDGET_PART_TTL_MS = 10L * 60 * 1000
internal object WidgetImageStore {
    const val SOURCE_PX = 800
    private const val MAX_PX = 1200
    private const val MAX_BYTES = 16L * 1024 * 1024
    private const val MIN_CALL_MS = 800L
    const val RENDER_FETCH_BUDGET_MS = 5_000L
    const val WORKER_FETCH_BUDGET_MS = 90_000L
    private const val STORE_QUALITY = 90
    // 今日与预热各一把锁：预热明天的画要跑满 90 秒预算，
    // 与今日共用一把锁会把今日的取图一直挤成 FETCHING。
    private val todayMutex = Mutex()
    private val warmMutex = Mutex()
    private fun client(timeout: Long, unit: TimeUnit): OkHttpClient = NetModule.shared.newBuilder().connectTimeout(timeout, unit).readTimeout(timeout, unit).callTimeout(timeout, unit).build()
    private val renderClient by lazy { client(3, TimeUnit.SECONDS) }
    private val workerClient by lazy { client(10, TimeUnit.SECONDS) }
    private fun dir(context: Context): File =
        File(context.noBackupFilesDir, "widget").apply { mkdirs() }
    fun sourceFile(context: Context, paintingId: Int, url: String): File =
        File(dir(context), "src_${artKey(paintingId, url)}_v$WIDGET_RENDER_VERSION.img")
    fun prewarmFile(context: Context, paintingId: Int, url: String): File =
        File(dir(context), "next_${artKey(paintingId, url)}_v$WIDGET_RENDER_VERSION.img")
    fun hasSource(context: Context, paintingId: Int, url: String): Boolean =
        sourceFile(context, paintingId, url).let { it.isFile && it.length() > 0L }
    fun hasPrewarm(context: Context, paintingId: Int, url: String): Boolean =
        prewarmFile(context, paintingId, url).let { it.isFile && it.length() > 0L }
    fun dropSource(context: Context, paintingId: Int, url: String) {
        try {
            sourceFile(context, paintingId, url).delete()
        } catch (_: Exception) {
            // Best effort: a surviving stale file is re-validated by decodeSource.
        } }
    private suspend fun adoptDaily( context: Context, url: String, target: File,
    ): Boolean = withContext(Dispatchers.IO) {
        val daily = DailyImageCache.cachedFile(context, url) ?: return@withContext false
        if (daily.length() <= 0L || daily.length() > MAX_BYTES) return@withContext false
        runCatching {
            val tmp = File(target.parentFile, "$target.name.part-daily${System.nanoTime()}")
            daily.copyTo(tmp, overwrite = true)
            if (!isImage(tmp)) {
                tmp.delete()
                return@runCatching false }
            if (!promote(tmp, target)) {
                tmp.delete()
                return@runCatching false }
            true
        }.getOrDefault(false) }
    fun lastFetch(context: Context): WidgetFetchRecord? {        val prefs = context.getSharedPreferences(FETCH_PREFS, Context.MODE_PRIVATE)
        val name = prefs.getString(KEY_STATE, null) ?: return null
        val state = runCatching { WidgetFetchState.valueOf(name) }.getOrNull() ?: return null
        return WidgetFetchRecord( state = state, detail = prefs.getString(KEY_DETAIL, null).orEmpty(), atMillis = prefs.getLong(KEY_AT, 0L)
        ) }
    private fun record(context: Context, state: WidgetFetchState, detail: String = ""): WidgetFetchRecord {
        val record = WidgetFetchRecord(state, detail, context.appClock().millis())
        context.getSharedPreferences(FETCH_PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_STATE, state.name)
            putString(KEY_DETAIL, detail)
            putLong(KEY_AT, record.atMillis)
        }
        // 只留非就绪状态：就绪每帧都会重记，会把真正的失败挤出环形缓冲。
        if (state != WidgetFetchState.READY) {
            WidgetTrace.event(state.name, detail, record.atMillis)
            if (state == WidgetFetchState.TIMEOUT || state == WidgetFetchState.ERROR) {
                WidgetTrace.flush(context)
            }
        }
        return record }
    suspend fun fetchForRender( context: Context, paintingId: Int, url: String,
    ): WidgetFetchRecord {
        if (hasSource(context, paintingId, url)) return record(context, WidgetFetchState.READY)
        if (adoptDaily(context, url, sourceFile(context, paintingId, url))) {
            pruneOthers(context, artKey(paintingId, url))
            return record(context, WidgetFetchState.READY) }
        val last = lastFetch(context)
        val now = context.appClock().millis()
        val since = now - (last?.atMillis ?: 0L)
        // 判定交给纯函数，模型检查穷举它；这里只负责执行结论。
        when (WidgetFetchPolicy.decide(
            hasSource = hasSource(context, paintingId, url),
            last = last?.state,
            sinceMs = since,
            online = online(context),
        )) {
            WidgetFetchPolicy.Decision.THROTTLED -> if (last != null) return last
            WidgetFetchPolicy.Decision.OFFLINE -> return record(context, WidgetFetchState.OFFLINE)
            else -> Unit
        }
        return ensure(context, paintingId, url, RENDER_FETCH_BUDGET_MS, renderPath = true) }
    suspend fun storeFromApp(context: Context, paintingId: Int, url: String, source: Bitmap): WidgetFetchRecord =
        withContext(Dispatchers.IO) {
            if (hasSource(context, paintingId, url)) return@withContext record(context, WidgetFetchState.READY)
            try {
                val target = sourceFile(context, paintingId, url)
                val software = if (source.config == Bitmap.Config.HARDWARE) {
                    source.copy(Bitmap.Config.ARGB_8888, false) ?: return@withContext record(context, WidgetFetchState.ERROR, "hardware copy")
                } else {
                    source }
                val stored = runCatching { scaleForStore(software) }.getOrDefault(software)
                val tmp = File(target.parentFile, target.name + ".part-app" + System.nanoTime())
                var written = false
                try {
                    written = tmp.outputStream().use {
                        stored.compress(Bitmap.CompressFormat.JPEG, STORE_QUALITY, it) }
                } catch (e: IOException) {
                    Log.w(TAG, "could not write the app's bitmap for painting $paintingId", e)
                } finally {
                    if (stored !== software) stored.recycle()
                    if (software !== source) software.recycle() }
                if (!written || tmp.length() <= 0L) {
                    tmp.delete()
                    return@withContext record(context, WidgetFetchState.ERROR, "compress") }
                if (!promote(tmp, target)) {
                    tmp.delete()
                    return@withContext record(context, WidgetFetchState.ERROR, "rename") }
                pruneOthers(context, artKey(paintingId, url))
                record(context, WidgetFetchState.READY)
            } catch (e: IOException) {
                Log.w(TAG, "could not store the app's painting $paintingId", e)
                record(context, WidgetFetchState.ERROR) } }
    private fun scaleForStore(source: Bitmap): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= MAX_PX) return source
        val scale = MAX_PX.toFloat() / longest
        return source.scale( (source.width * scale).roundToInt().coerceAtLeast(1), (source.height * scale).roundToInt().coerceAtLeast(1) ) }
    suspend fun ensure( context: Context, paintingId: Int, url: String, budgetMs: Long = WORKER_FETCH_BUDGET_MS, renderPath: Boolean = false, requireUnmetered: Boolean = false,
    ): WidgetFetchRecord {
        if (hasSource(context, paintingId, url)) return record(context, WidgetFetchState.READY)
        // 等锁要在预算内等，不能试一下就退回 FETCHING：那会把「正在取」记成终态，
        // 之后每一帧都显示「取图中…」，而 worker 重试耗尽后也没人再来。
        val done = withTimeoutOrNull(budgetMs.coerceAtLeast(MIN_CALL_MS)) {
            todayMutex.withLock { downloadToday(context, paintingId, url, renderPath, requireUnmetered) }
        }
        return done ?: record(context, WidgetFetchState.TIMEOUT)
    }

    private suspend fun downloadToday( context: Context, paintingId: Int, url: String, renderPath: Boolean, requireUnmetered: Boolean,
    ): WidgetFetchRecord {
        if (hasSource(context, paintingId, url)) return record(context, WidgetFetchState.READY)
        val target = sourceFile(context, paintingId, url)
        if (adoptDaily(context, url, target)) {
            pruneOthers(context, artKey(paintingId, url))
            return record(context, WidgetFetchState.READY) }
        // 后台 worker / 定时预取：计费网络下不下载，保留上一张已就绪图，
        // 状态停在可重试的离线档，既不标 READY 也不判永久失败；主动路径放行移动数据。
        when (decideFetchGate(
            userInitiated = !requireUnmetered,
            hasInternet = online(context),
            notMetered = unmetered(context),
        )) {
            FetchGate.DEFER_METERED -> return deferBackground(context)
            FetchGate.OFFLINE -> return record(context, WidgetFetchState.OFFLINE)
            FetchGate.PROCEED -> {}
        }
        if (hasSource(context, paintingId, url)) return record(context, WidgetFetchState.READY)
        val warmed = prewarmFile(context, paintingId, url)
        if (warmed.isFile && warmed.length() > 0L && warmed.renameTo(target)) {
            pruneOthers(context, artKey(paintingId, url))
            return record(context, WidgetFetchState.READY) }
        if (warmed.isFile) warmed.delete()
        val candidates = CommonsImage.widgetCandidates(url, SOURCE_PX)
        val attempt = downloadCandidates(
            if (renderPath) renderClient else workerClient,
            candidates,
            target,
            if (renderPath) RENDER_FETCH_BUDGET_MS else WORKER_FETCH_BUDGET_MS
        )
        val record = when (attempt) {
            is Attempt.Ok -> {
                pruneOthers(context, artKey(paintingId, url))
                record(context, WidgetFetchState.READY) }
            is Attempt.Http -> record(context, WidgetFetchState.HTTP, attempt.code.toString())
            Attempt.NotImage -> record(context, WidgetFetchState.NOT_IMAGE)
            Attempt.Timeout -> record(context, WidgetFetchState.TIMEOUT)
            Attempt.Failure -> record(context, WidgetFetchState.ERROR)
        }
        Log.w(TAG, "no candidate answered for painting $paintingId (${record.state} ${record.detail})")
        return record
    }

    suspend fun prewarm(context: Context, paintingId: Int, url: String): Boolean =
        withContext(Dispatchers.IO) {
            if (hasSource(context, paintingId, url) || hasPrewarm(context, paintingId, url)) {
                return@withContext true }
            val target = prewarmFile(context, paintingId, url)
            if (adoptDaily(context, url, target)) {
                dir(context).listFiles()
                    ?.filter { it.name.startsWith("next_") && it != target }
                    ?.forEach { it.delete() }
                return@withContext true }
            // 预热是明天的事，今天的事优先；拿不到预热锁就直接放弃，不插队。
            if (!warmMutex.tryLock()) return@withContext hasPrewarm(context, paintingId, url)
            try {
                if (hasSource(context, paintingId, url) || hasPrewarm(context, paintingId, url)) {
                    return@withContext true }
                // 预热明日画作纯属后台预取：移动数据下不消耗流量，等下一个非计费窗口。
                if (!unmetered(context)) return@withContext false
                val candidates = CommonsImage.widgetCandidates(url, SOURCE_PX)
                if (downloadCandidates(workerClient, candidates, target, WORKER_FETCH_BUDGET_MS) is Attempt.Ok) {
                    dir(context).listFiles()
                        ?.filter { it.name.startsWith("next_") && it != target }
                        ?.forEach { it.delete() }
                    return@withContext true }
                Log.w(TAG, "could not pre-warm painting $paintingId")
                false
            } finally {
                warmMutex.unlock() } }

    /**
     * 首页（[DailyImageCache]）已经按 url 缓存原件：直接借它，小组件与详情页看到的
     * 就永远是同一张图，而不必再等一次 800px 下载。缓存按地址命名，换画即换文件。
     */
    fun decodeDaily(context: Context, url: String): Bitmap? {
        val file = DailyImageCache.cachedFile(context, url)?.takeIf { it.isFile && it.length() > 0L } ?: return null
        return runCatching { decode(file) }.getOrNull() }

    fun decodeSource(context: Context, paintingId: Int, url: String): Bitmap? {
        val file = sourceFile(context, paintingId, url).takeIf { it.isFile }
            ?: prewarmFile(context, paintingId, url).takeIf { it.isFile } ?: return null
        val decoded = runCatching { decode(file) }
            .onFailure { Log.w(TAG, "cached source unreadable for painting $paintingId", it) }
            .getOrNull()
        // A corrupt/truncated source with a non-zero length would otherwise
        // make hasSource() true forever and suppress every re-download.
        if (decoded == null) file.delete()
        return decoded }
    fun sourceAspect(context: Context, paintingId: Int, url: String): Float? {
        val file = sourceFile(context, paintingId, url).takeIf { it.isFile && it.length() > 0L }
            ?: prewarmFile(context, paintingId, url).takeIf { it.isFile && it.length() > 0L } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        return runCatching {
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w > 0 && h > 0) w.toFloat() / h.toFloat() else null
        }.getOrNull() }
    private fun decode(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_PX) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return BitmapFactory.decodeFile(file.absolutePath, options) }
    private sealed interface Attempt {
        object Ok : Attempt
        data class Http(val code: Int) : Attempt
        object NotImage : Attempt
        object Timeout : Attempt
        object Failure : Attempt }
    private fun downloadCandidates( client: OkHttpClient, candidates: List<String>, target: File, budgetMs: Long
    ): Attempt {
        val deadline = SystemClock.elapsedRealtime() + budgetMs
        var last: Attempt = Attempt.Timeout
        for ((index, candidate) in candidates.withIndex()) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining < MIN_CALL_MS) break
            val slotsLeft = candidates.size - index
            val allowance = if (slotsLeft <= 1) remaining
                else minOf(remaining, (remaining / slotsLeft).coerceAtLeast(MIN_CALL_MS))
            val attempt = try {
                download(client, candidate, target, allowance)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Attempt.Failure }
            if (attempt is Attempt.Ok) return attempt
            last = attempt }
        return last }
    private fun promote(tmp: File, target: File): Boolean {
        if (tmp.renameTo(target)) return true
        target.delete()
        return tmp.renameTo(target) }
    private fun download(client: OkHttpClient, url: String, target: File, budgetMs: Long): Attempt {
        val tmp = File(target.parentFile, target.name + ".part")
        var ok = false
        try {
            val bounded = client.newBuilder().callTimeout(budgetMs.coerceAtLeast(MIN_CALL_MS), TimeUnit.MILLISECONDS).build()
            bounded.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return Attempt.Http(response.code)
                val declared = response.body.contentLength()
                if (declared > MAX_BYTES) {
                    Log.w(TAG, "refusing a $declared byte body from $url")
                    return Attempt.Http(413) }
                tmp.outputStream().use { out ->
                    response.body.byteStream().use { input ->
                        val buffer = ByteArray(8 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > MAX_BYTES) throw IOException("body over the ${MAX_BYTES} byte cap")
                            out.write(buffer, 0, read) } } } }
            if (tmp.length() == 0L) return Attempt.NotImage
            if (!isImage(tmp)) {
                Log.w(TAG, "not an image: $url (${tmp.length()} bytes)")
                return Attempt.NotImage }
            if (!promote(tmp, target)) return Attempt.Failure
            ok = true
            return Attempt.Ok
        } catch (e: InterruptedIOException) {
            Log.w(TAG, "candidate timed out: $url (${e.message})")
            return Attempt.Timeout
        } catch (e: IOException) {
            Log.w(TAG, "candidate failed: $url (${e.message})")
            return Attempt.Failure
        } finally {
            if (!ok) tmp.delete() } }
    private fun isImage(file: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0 }
    private fun online(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
    /** 后台路径专用：除有网外还必须是非计费网络，口径与 ExhibitionImageCache 一致。 */
    private fun unmetered(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return backgroundFetchAllowed(
            hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            notMetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        ) }
    private fun deferBackground(context: Context): WidgetFetchRecord {
        val previous = lastFetch(context)
        val state = backgroundDeferState(previous?.state)
        return if (state == WidgetFetchState.READY && previous != null) previous
        else record(context, state, DETAIL_METERED) }
    private fun pruneOthers(context: Context, keepToken: String) {
        val now = context.appClock().millis()
        try {
            dir(context).listFiles()?.forEach { file ->
                if (!keepWidgetCacheFile(file.name, now - file.lastModified(), keepToken)) {
                    file.delete() } }
        } catch (_: Exception) {
            // Stale crops only cost disk until the next prune.
        } }
    private const val TAG = "WidgetImageStore"
    private const val FETCH_PREFS = "widget_fetch"
    private const val KEY_STATE = "state"
    private const val KEY_DETAIL = "detail"
    private const val KEY_AT = "at" }
/** 后台预取门禁：有网且非计费网络才放行；纯布尔判断，便于在纯 JUnit 下覆盖。 */
internal fun backgroundFetchAllowed(hasInternet: Boolean, notMetered: Boolean): Boolean =
    hasInternet && notMetered

/** OFFLINE 档的细分原因：后台取图被计费网络拦下（区别于完全无网络），随 detail 持久化。 */
internal const val DETAIL_METERED = "metered"

/** 本次取图是否必须走非计费网络：用户在场主动触发放行移动数据，后台路径严格非计费。 */
internal fun requireUnmeteredFor(userInitiated: Boolean): Boolean = !userInitiated

/** 取图门禁裁决结果（纯函数输出，便于在纯 JUnit 下覆盖）。 */
internal enum class FetchGate { PROCEED, DEFER_METERED, OFFLINE }

/**
 * 门禁纯函数：主动路径只要有网就放行（移动数据也可补拉）；后台路径在计费网络下暂缓。
 * 优先级：先判完全无网络（离线），再判计费暂缓——断网时不能把状态说成“等待 Wi-Fi”。
 * [notMetered] 口径与 [unmetered] 一致：有网且非计费才算 true（离线时为 false）。
 * 裁决口径与 [ensure] 里的网络检查保持一致。
 */
internal fun decideFetchGate(
    userInitiated: Boolean,
    hasInternet: Boolean,
    notMetered: Boolean,
): FetchGate = when {
    !hasInternet -> FetchGate.OFFLINE
    !userInitiated && !notMetered -> FetchGate.DEFER_METERED
    else -> FetchGate.PROCEED
}

/** 计费网络下跳过后台取图时的状态裁决：已有就绪图就保留，否则落到可重试的离线档。 */
internal fun backgroundDeferState(previous: WidgetFetchState?): WidgetFetchState =
    if (previous == WidgetFetchState.READY) WidgetFetchState.READY else WidgetFetchState.OFFLINE

/**
 * 画作在小组件缓存里的身份 = 槽位号 + 图片地址指纹。
 *
 * 槽位号（paintingId）只表示"一年的第几天"，策展换画时同一个槽位的 id 不变；
 * 若缓存文件只按 id 命名，换画之后小组件会把上一张的照片当作有效缓存一直复用，
 * 于是标题已经换成新画、图还是旧的。把地址指纹并进文件名，换画即换缓存。
 */
internal fun artKey(paintingId: Int, url: String): String = "${paintingId}_${urlFingerprint(url)}"

/** 地址的 8 位指纹：同一张画（同一地址）稳定，换画（换地址）必变。 */
internal fun urlFingerprint(url: String): String = runCatching {
    MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        .take(4).joinToString("") { "%02x".format(it.toInt() and 0xff) }
}.getOrDefault("00000000")

internal fun keepWidgetCacheFile(name: String, ageMillis: Long, keepToken: String): Boolean {
    val part = name.contains(".part")
    val source = "src_${keepToken}_v$WIDGET_RENDER_VERSION"
    val cropPrefix = "${keepToken}_"
    val cropSuffix = "_v$WIDGET_RENDER_VERSION.jpg"
    val warmSuffix = "_v$WIDGET_RENDER_VERSION.img"
    return (part && ageMillis in 0 until WIDGET_PART_TTL_MS) ||
        (!part && name.startsWith(source)) ||
        (!part && name.startsWith("next_") && name.endsWith(warmSuffix)) ||
        (!part && name.startsWith(cropPrefix) && name.endsWith(cropSuffix)) }
internal enum class WidgetFetchState { READY, FETCHING, OFFLINE, TIMEOUT, HTTP, NOT_IMAGE, ERROR }
internal data class WidgetFetchRecord( val state: WidgetFetchState, val detail: String, val atMillis: Long, )
