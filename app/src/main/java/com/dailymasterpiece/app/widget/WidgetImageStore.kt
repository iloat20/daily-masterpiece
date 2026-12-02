package com.dailymasterpiece.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.img.DailyImageCache
import com.dailymasterpiece.app.data.net.NetModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Bump when [WidgetArt.photo]/[WidgetArt.wall] output or the panel geometry
 * changes, and when this store's on-disk layout changes: the crop and the
 * source file are both keyed by it, so an unbumped install would keep serving
 * bitmaps baked by the previous build.
 *
 * 7 is the render-path fetch: a missing source is now filled by the widget
 * itself (bounded), not only by the worker, and a failed fetch is remembered
 * so the panel can say why instead of showing a silent placeholder.
 *
 * 8 is the 7:3 split with the black brick wall and the narrower caption
 * gutter: the crops are baked against a panel width that no longer exists in
 * 7, and the wall is no longer the colour it was.
 *
 * 9 moves the widget's own source and crops from `cacheDir` to
 * `noBackupFilesDir`, and lets the panel adopt the daily wall's persistent
 * 960px file before it considers the network. The cache is part of the app's
 * private data now, not a directory the system may sweep under storage
 * pressure.
 *
 * 10 bakes the photo with aspect-fit instead of centre-crop: the panel now
 * shows the whole cached home painting, so the previous crops are invalid.
 *
 * 11 sizes the photo column from the canvas ratio and bakes a cover fill:
 * the bars from 10 are gone, the 7:3 geometry is retired, and crops from a
 * 70%-wide column no longer match the panel.
 */
internal const val WIDGET_RENDER_VERSION = 11

/**
 * The painting's source bytes on disk, and the only place the widget network
 * request lives.
 *
 * The download has two callers. [WidgetUpdateWorker] is the main path: a
 * worker gets minutes, so it can try every candidate and pre-warm tomorrow.
 * The second caller is the render itself, and it exists because a panel that
 * relies on WorkManager alone can stay blank forever on a device whose jobs
 * are frozen — the composition is the one widget code path the launcher
 * definitely runs. That fetch is strictly bounded ([RENDER_FETCH_BUDGET_MS])
 * and only fires when the disk has no source, so the normal render still
 * touches nothing but prefs and files.
 */
internal object WidgetImageStore {

    /**
     * The width the widget asks for. 800px is deliberate: NGA and most IIIF
     * hosts store an `!800,800` display variant, so the sized request *is* the
     * stored URL — one fast request instead of a needless second variant. The
     * photo panel is at most ~640dp wide; 800px covers it on a 2x screen and
     * degrades gracefully above that.
     */
    const val SOURCE_PX = 800

    /** Decoded longest edge, whatever the host actually served. */
    private const val MAX_PX = 1200

    /** A 800px JPEG is well under this; the cap only guards a bad URL. */
    private const val MAX_BYTES = 16L * 1024 * 1024

    /** Below this there is no point opening a socket; keeps the budget honest. */
    private const val MIN_CALL_MS = 800L

    /**
     * A render may spend this long on the network before it paints the
     * placeholder. The launcher tolerates ~10 s for an appwidget update, and
     * the bake that follows costs well under a second; a museum CDN that needs
     * longer than this (Cleveland answers 420 KB in ~7 s from this network) is
     * left to the worker, which has minutes.
     */
    const val RENDER_FETCH_BUDGET_MS = 5_000L

    /** A worker has minutes: every candidate, at full size, then pre-warm. */
    const val WORKER_FETCH_BUDGET_MS = 90_000L

    /** One automatic retry per minute: a resize burst must not re-download. */
    private const val RETRY_GAP_MS = 60_000L

    /** Quality of the JPEG the app hands over; a painting is opaque, so 90 is lossless enough. */
    private const val STORE_QUALITY = 90

    /** One fetch at a time: placement, a resize, the nightly run and the
     *  render all collide. */
    private val mutex = Mutex()

    private fun client(timeout: Long, unit: TimeUnit): OkHttpClient =
        NetModule.shared.newBuilder()
            .connectTimeout(timeout, unit)
            .readTimeout(timeout, unit)
            .callTimeout(timeout, unit)
            .build()

    /**
     * Tight budget for the render: a museum host that is merely slow must not
     * hold the launcher's update, and the shared client's RetryInterceptor
     * still replays one transient failure inside it.
     */
    private val renderClient by lazy { client(3, TimeUnit.SECONDS) }

    /**
     * A worker has minutes, not the ~10 s a widget broadcast is given. The
     * shared client's RetryInterceptor still replays transient failures inside
     * it.
     */
    private val workerClient by lazy { client(10, TimeUnit.SECONDS) }

    /**
     * Persistent, app-private: the panel is the one place a user expects to
     * work after a night offline, and `cacheDir` is what Android sweeps first
     * when storage is tight. No backup: these files are derivable and can be
     * hundreds of KB per panel.
     */
    private fun dir(context: Context): File =
        File(context.noBackupFilesDir, "widget").apply { mkdirs() }

    fun sourceFile(context: Context, paintingId: Int): File =
        File(dir(context), "src_${paintingId}_v$WIDGET_RENDER_VERSION.img")

    /**
     * Tomorrow's source, downloaded during the evening so the midnight flip
     * does not have to wait on the network. Kept under its own name so a
     * pre-warm never masquerades as today's painting.
     */
    fun prewarmFile(context: Context, paintingId: Int): File =
        File(dir(context), "next_${paintingId}_v$WIDGET_RENDER_VERSION.img")

    fun hasSource(context: Context, paintingId: Int): Boolean =
        sourceFile(context, paintingId).let { it.isFile && it.length() > 0L }

    fun hasPrewarm(context: Context, paintingId: Int): Boolean =
        prewarmFile(context, paintingId).let { it.isFile && it.length() > 0L }

    fun dropSource(context: Context, paintingId: Int) {
        runCatching { sourceFile(context, paintingId).delete() }
    }

    /**
     * Copies the daily wall's persistent frame into this painting's widget
     * source slot, when it exists.
     *
     * The Today screen already downloaded and validated the exact same
     * painting at 960px. Sharing that file means the panel is painted after
     * one Wi-Fi warm-up and a disk copy — no second museum request, and no
     * dependence on `cacheDir`, which Android may reclaim. This runs before
     * the online check on purpose: an offline phone with a pre-warmed daily
     * file can still paint the widget.
     */
    private suspend fun adoptDaily(
        context: Context,
        url: String,
        target: File,
    ): Boolean = withContext(Dispatchers.IO) {
        val daily = DailyImageCache.cachedFile(context, url) ?: return@withContext false
        if (daily.length() <= 0L || daily.length() > MAX_BYTES) return@withContext false
        runCatching {
            val tmp = File(target.parentFile, "$target.name.part-daily${System.nanoTime()}")
            daily.copyTo(tmp, overwrite = true)
            if (!isImage(tmp)) {
                tmp.delete()
                return@runCatching false
            }
            if (!tmp.renameTo(target)) {
                target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.delete()
                    return@runCatching false
                }
            }
            true
        }.getOrDefault(false)
    }

    // ---- the fetch's own record -------------------------------------------

    /**
     * Why the last fetch ended the way it did. Written by both callers and
     * read by the composition, which prints it on the placeholder. Without
     * this a blank panel is indistinguishable from a widget that never ran,
     * and every remote guess about the cause is the same guess.
     */
    fun lastFetch(context: Context): WidgetFetchRecord? {
        val prefs = context.getSharedPreferences(FETCH_PREFS, Context.MODE_PRIVATE)
        val name = prefs.getString(KEY_STATE, null) ?: return null
        val state = runCatching { WidgetFetchState.valueOf(name) }.getOrNull() ?: return null
        return WidgetFetchRecord(
            state = state,
            detail = prefs.getString(KEY_DETAIL, null).orEmpty(),
            atMillis = prefs.getLong(KEY_AT, 0L)
        )
    }

    private fun record(context: Context, state: WidgetFetchState, detail: String = ""): WidgetFetchRecord {
        val record = WidgetFetchRecord(state, detail, System.currentTimeMillis())
        context.getSharedPreferences(FETCH_PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_STATE, state.name)
            .putString(KEY_DETAIL, detail)
            .putLong(KEY_AT, record.atMillis)
            .apply()
        return record
    }

    /**
     * The render's last-resort fetch.
     *
     * Returns what the panel should say. [WidgetFetchState.READY] means the
     * bytes are on disk now; anything else is a reason, not an error to throw.
     */
    suspend fun fetchForRender(
        context: Context,
        paintingId: Int,
        url: String,
    ): WidgetFetchRecord {
        if (hasSource(context, paintingId)) return record(context, WidgetFetchState.READY)
        // The daily wall's Wi-Fi preload already proved the pixels. Adopt it
        // before the online/retry checks so a flight-mode render still paints.
        if (adoptDaily(context, url, sourceFile(context, paintingId))) {
            pruneOthers(context, paintingId)
            return record(context, WidgetFetchState.READY)
        }
        val last = lastFetch(context)
        val now = System.currentTimeMillis()
        // A resize emits several compositions back to back; the first one
        // already spent the budget, so the rest read its verdict. A `READY`
        // record without a file means the cache was swept after that success,
        // which must not suppress the retry.
        val since = now - (last?.atMillis ?: 0L)
        if (last != null && last.state != WidgetFetchState.READY && since > 0L && since < RETRY_GAP_MS) {
            return last
        }
        if (!online(context)) return record(context, WidgetFetchState.OFFLINE)
        return ensure(context, paintingId, url, RENDER_FETCH_BUDGET_MS, renderPath = true)
    }

    /**
     * Takes the painting the app has already decoded on screen.
     *
     * The 今日 page and the panel used to fetch the same museum file twice — Coil
     * at 1080px for the wall, this store at 800px for the widget. On a host that
     * re-renders a 14 645px master for every size (Rijks needs 2.6–7.7 s for its
     * cold 800px), the second request is exactly why the panel stayed a
     * placeholder for minutes after the painting was already hanging in the app.
     * Handing the decoded bitmap over removes that request: the bytes have been
     * proven reachable and decoded, so the panel only has to bake its crop.
     *
     * Never called with a painting the widget does not already agree is today's
     * (the caller checks the snapshot), so the write cannot replace today's
     * source with an archived day's pick.
     *
     * This write deliberately does **not** take the download [mutex]: the
     * worker may be holding it for up to its ninety-second budget on the very
     * museum host that is slow today, and waiting there would recreate the
     * minutes-long blank this hand-over exists to remove. The bytes are written
     * to a uniquely named temp file and renamed into place, which is atomic for
     * readers; a concurrent download of the same painting writes the same
     * source, so whichever rename lands last is still today's painting.
     */
    suspend fun storeFromApp(context: Context, paintingId: Int, source: Bitmap): WidgetFetchRecord =
        withContext(Dispatchers.IO) {
            if (hasSource(context, paintingId)) return@withContext record(context, WidgetFetchState.READY)
            try {
                val target = sourceFile(context, paintingId)
                // RemoteViews cannot carry a hardware bitmap, and the crop is
                // baked from a software decode anyway; copy it before compressing.
                val software = if (source.config == Bitmap.Config.HARDWARE) {
                    source.copy(Bitmap.Config.ARGB_8888, false)
                        ?: return@withContext record(context, WidgetFetchState.ERROR, "hardware copy")
                } else {
                    source
                }
                val stored = runCatching { scaleForStore(software) }.getOrDefault(software)
                val tmp = File(target.parentFile, target.name + ".part-app" + System.nanoTime())
                var written = false
                try {
                    written = tmp.outputStream().use {
                        stored.compress(Bitmap.CompressFormat.JPEG, STORE_QUALITY, it)
                    }
                } catch (e: IOException) {
                    Log.w(TAG, "could not write the app's bitmap for painting $paintingId", e)
                } finally {
                    if (stored !== software) stored.recycle()
                    if (software !== source) software.recycle()
                }
                if (!written || tmp.length() <= 0L) {
                    runCatching { tmp.delete() }
                    return@withContext record(context, WidgetFetchState.ERROR, "compress")
                }
                if (!tmp.renameTo(target)) {
                    target.delete()
                    if (!tmp.renameTo(target)) {
                        runCatching { tmp.delete() }
                        return@withContext record(context, WidgetFetchState.ERROR, "rename")
                    }
                }
                pruneOthers(context, paintingId)
                record(context, WidgetFetchState.READY)
            } catch (e: IOException) {
                Log.w(TAG, "could not store the app's painting $paintingId", e)
                record(context, WidgetFetchState.ERROR)
            }
        }

    /**
     * Keeps the hand-over in the same size class as a downloaded source: the
     * decoder caps its work at [MAX_PX], so a 1080px frame from the wall is
     * stored as-is and a tablet-sized decode is shrunk first.
     */
    private fun scaleForStore(source: Bitmap): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= MAX_PX) return source
        val scale = MAX_PX.toFloat() / longest
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).roundToInt().coerceAtLeast(1),
            (source.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
    }

    /**
     * Downloads the source unless it is already cached, and reports the
     * outcome. `READY` means the bytes are on disk afterwards, so the caller
     * knows whether to schedule another try.
     *
     * A pre-warmed file for the same painting is promoted instead of fetched:
     * that is the path the midnight flip takes, and it is disk-only.
     */
    suspend fun ensure(
        context: Context,
        paintingId: Int,
        url: String,
        budgetMs: Long = WORKER_FETCH_BUDGET_MS,
        renderPath: Boolean = false,
    ): WidgetFetchRecord = withContext(Dispatchers.IO) {
        if (hasSource(context, paintingId)) return@withContext record(context, WidgetFetchState.READY)
        val target = sourceFile(context, paintingId)
        // Disk before network: a daily preload is exactly the same painting.
        if (adoptDaily(context, url, target)) {
            pruneOthers(context, paintingId)
            return@withContext record(context, WidgetFetchState.READY)
        }
        if (!online(context)) return@withContext record(context, WidgetFetchState.OFFLINE)
        // Another render or the worker owns the socket; report what is known
        // instead of queueing behind it and blowing the broadcast budget.
        if (!mutex.tryLock()) {
            return@withContext lastFetch(context) ?: record(context, WidgetFetchState.FETCHING)
        }
        try {
            if (hasSource(context, paintingId)) return@withContext record(context, WidgetFetchState.READY)
            val warmed = prewarmFile(context, paintingId)
            if (warmed.isFile && warmed.length() > 0L && warmed.renameTo(target)) {
                pruneOthers(context, paintingId)
                return@withContext record(context, WidgetFetchState.READY)
            }
            if (warmed.isFile) runCatching { warmed.delete() }
            val deadline = SystemClock.elapsedRealtime() + budgetMs
            var failure = WidgetFetchState.TIMEOUT
            var detail = ""
            val candidates = CommonsImage.widgetCandidates(url, SOURCE_PX)
            for ((index, candidate) in candidates.withIndex()) {
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining < MIN_CALL_MS) break
                // Split the budget across the candidates instead of letting the
                // first one eat all of it: a 800px request that times out on a
                // cold museum resize otherwise leaves the 640/400 fallback no
                // time at all, and the panel stays empty even though a smaller
                // rendition would have answered. Equal slices keep the last
                // candidate reachable; the worker's 90 s simply gives each one
                // more room.
                val slotsLeft = candidates.size - index
                val allowance =
                    if (slotsLeft <= 1) remaining
                    else minOf(remaining, (remaining / slotsLeft).coerceAtLeast(MIN_CALL_MS))
                // A blank or malformed row URL throws in OkHttp's builder;
                // that must fail this candidate, not the whole render.
                val attempt = runCatching {
                    download(if (renderPath) renderClient else workerClient, candidate, target, allowance)
                }.getOrElse { Attempt.Failure }
                when (attempt) {
                    is Attempt.Ok -> {
                        // Only today's painting is ever on screen; keeping the
                        // previous days' sources would grow the cache by ~200 KB
                        // per day for the life of the install.
                        pruneOthers(context, paintingId)
                        return@withContext record(context, WidgetFetchState.READY)
                    }
                    is Attempt.Http -> {
                        failure = WidgetFetchState.HTTP
                        detail = attempt.code.toString()
                    }
                    Attempt.NotImage -> {
                        failure = WidgetFetchState.NOT_IMAGE
                        detail = ""
                    }
                    Attempt.Timeout -> {
                        failure = WidgetFetchState.TIMEOUT
                        detail = ""
                    }
                    Attempt.Failure -> {
                        failure = WidgetFetchState.ERROR
                        detail = ""
                    }
                }
            }
            Log.w(TAG, "no candidate answered for painting $paintingId ($failure $detail)")
            record(context, failure, detail)
        } finally {
            mutex.unlock()
        }
    }

    /**
     * Fetches tomorrow's painting while the device is likely on Wi-Fi and awake.
     *
     * This is what keeps the midnight change instant: by the time the date
     * rolls over, the bytes are already on disk, so the flip only has to
     * decode and bake the crop. Without it every rollover pays a 2–20 s
     * museum-host download and the panel sits on its placeholder.
     */
    suspend fun prewarm(context: Context, paintingId: Int, url: String): Boolean =
        withContext(Dispatchers.IO) {
            if (hasSource(context, paintingId) || hasPrewarm(context, paintingId)) {
                return@withContext true
            }
            val target = prewarmFile(context, paintingId)
            // Tomorrow is already in the daily cache: promote it without a
            // museum request, exactly like today's render path.
            if (adoptDaily(context, url, target)) {
                dir(context).listFiles()
                    ?.filter { it.name.startsWith("next_") && it != target }
                    ?.forEach { it.delete() }
                return@withContext true
            }
            if (!mutex.tryLock()) return@withContext hasPrewarm(context, paintingId)
            try {
                if (hasSource(context, paintingId) || hasPrewarm(context, paintingId)) {
                    return@withContext true
                }
                val deadline = SystemClock.elapsedRealtime() + WORKER_FETCH_BUDGET_MS
                val candidates = CommonsImage.widgetCandidates(url, SOURCE_PX)
                for ((index, candidate) in candidates.withIndex()) {
                    val remaining = deadline - SystemClock.elapsedRealtime()
                    if (remaining < MIN_CALL_MS) break
                    // Same split as `ensure`: a hanging 800px resize must not
                    // spend the whole 90 s and leave the thumb untried.
                    val slotsLeft = candidates.size - index
                    val allowance =
                        if (slotsLeft <= 1) remaining
                        else minOf(remaining, (remaining / slotsLeft).coerceAtLeast(MIN_CALL_MS))
                    if (download(workerClient, candidate, target, allowance) is Attempt.Ok) {
                        // One day of warmth is all the panel can use; an
                        // abandoned pre-warm from an older day would linger.
                        dir(context).listFiles()
                            ?.filter { it.name.startsWith("next_") && it != target }
                            ?.forEach { it.delete() }
                        return@withContext true
                    }
                }
                Log.w(TAG, "could not pre-warm painting $paintingId")
                false
            } finally {
                mutex.unlock()
            }
        }

    /** Null when the file is absent or unreadable; a corrupt file is deleted. */
    fun decodeSource(context: Context, paintingId: Int): Bitmap? {
        val file = sourceFile(context, paintingId).takeIf { it.isFile }
            // A pre-warm that the worker has not promoted yet is still the
            // right painting for this id; a render may use it as-is.
            ?: prewarmFile(context, paintingId).takeIf { it.isFile }
            ?: return null
        return runCatching { decode(file) }
            .onFailure { Log.w(TAG, "cached source unreadable for painting $paintingId", it) }
            .getOrNull()
    }

    /**
     * The canvas ratio without decoding the pixels: the widget sizes its
     * photo column from this before it bakes, so the painting is never
     * squeezed into a column of the wrong shape.
     */
    fun sourceAspect(context: Context, paintingId: Int): Float? {
        val file = sourceFile(context, paintingId).takeIf { it.isFile && it.length() > 0L }
            ?: prewarmFile(context, paintingId).takeIf { it.isFile && it.length() > 0L }
            ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        return runCatching {
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w > 0 && h > 0) w.toFloat() / h.toFloat() else null
        }.getOrNull()
    }

    private fun decode(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        // Halve the decode while the long edge is still twice MAX_PX: the
        // 12 000px Getty/NGA scans are the reason a full decode is not free,
        // and a Cleveland `_web` file is 1970×3400 though only ~280 KB.
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_PX) sample *= 2

        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            // RemoteViews parcels the bitmap to the launcher, so a hardware
            // bitmap (which is not parcelable) would fail at update time.
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        // Decode straight from the file. `readBytes()` used to copy the whole
        // JPEG into a ByteArray first — for a 4 MB source that is 4 MB of heap
        // held only to hand it to BitmapFactory.
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    private sealed interface Attempt {
        object Ok : Attempt
        data class Http(val code: Int) : Attempt
        object NotImage : Attempt
        object Timeout : Attempt
        object Failure : Attempt
    }

    /**
     * Streams one candidate into [target] via a `.part` file.
     *
     * Streaming, not `body.bytes()`: the retry interceptor may replay this
     * call, and a single 16 MB spike on a low-end device is exactly the
     * allocation an app with a widget should not make.
     *
     * The body is checked before it is promoted: a captive portal, a museum
     * error page or a Cloudflare challenge answers 200 with HTML, and accepting
     * that would fill the cache with bytes no decoder can read.
     */
    private fun download(client: OkHttpClient, url: String, target: File, budgetMs: Long): Attempt {
        val tmp = File(target.parentFile, target.name + ".part")
        var ok = false
        try {
            // The budget is per call, not per candidate list: a host that
            // answered nothing for three seconds must not get another three
            // while the launcher is waiting on this render.
            val bounded = client.newBuilder()
                .callTimeout(budgetMs.coerceAtLeast(MIN_CALL_MS), TimeUnit.MILLISECONDS)
                .build()
            bounded.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return Attempt.Http(response.code)
                val declared = response.body.contentLength()
                if (declared > MAX_BYTES) {
                    Log.w(TAG, "refusing a $declared byte body from $url")
                    return Attempt.Http(413)
                }
                tmp.outputStream().use { out ->
                    response.body.byteStream().use { input ->
                        val buffer = ByteArray(8 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > MAX_BYTES) throw IOException("body over the ${MAX_BYTES} byte cap")
                            out.write(buffer, 0, read)
                        }
                    }
                }
            }
            if (tmp.length() == 0L) return Attempt.NotImage
            if (!isImage(tmp)) {
                Log.w(TAG, "not an image: $url (${tmp.length()} bytes)")
                return Attempt.NotImage
            }
            // Temp + rename: the worker and a concurrent render can both be
            // writing, and a reader must never see a half-written file.
            if (!tmp.renameTo(target)) {
                target.delete()
                if (!tmp.renameTo(target)) return Attempt.Failure
            }
            ok = true
            return Attempt.Ok
        } catch (e: InterruptedIOException) {
            Log.w(TAG, "candidate timed out: $url (${e.message})")
            return Attempt.Timeout
        } catch (e: IOException) {
            Log.w(TAG, "candidate failed: $url (${e.message})")
            return Attempt.Failure
        } finally {
            if (!ok) runCatching { tmp.delete() }
        }
    }

    /** Bounds-only decode: costs a header, not the pixels. */
    private fun isImage(file: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0
    }

    private fun online(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        // INTERNET, not VALIDATED: a VPN that has not been probed still
        // carries the request, and a failed probe must not become a permanent
        // "no network" on the panel.
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun pruneOthers(context: Context, keepPaintingId: Int) {
        val source = "src_${keepPaintingId}_v$WIDGET_RENDER_VERSION"
        val cropPrefix = "${keepPaintingId}_"
        val cropSuffix = "_v$WIDGET_RENDER_VERSION.jpg"
        val warmSuffix = "_v$WIDGET_RENDER_VERSION.img"
        runCatching {
            dir(context).listFiles()?.forEach { file ->
                val name = file.name
                // Sources and crops baked by an earlier version are pruned too:
                // they can never be rendered again, and a stale v6 crop of this
                // very painting would otherwise survive the bump. The single
                // `next_` source is tomorrow's pre-warm and must survive.
                // A `.part` file is an in-flight write, never garbage: another
                // writer (the app hand-over, a download) may be one rename away
                // from a valid source, and deleting it here would fail that
                // writer and cost the panel another retry.
                val ours = name.contains(".part") ||
                    name.startsWith(source) ||
                    (name.startsWith("next_") && name.endsWith(warmSuffix)) ||
                    (name.startsWith(cropPrefix) && name.endsWith(cropSuffix))
                if (!ours) file.delete()
            }
        }
    }

    private const val TAG = "WidgetImageStore"
    private const val FETCH_PREFS = "widget_fetch"
    private const val KEY_STATE = "state"
    private const val KEY_DETAIL = "detail"
    private const val KEY_AT = "at"
}

/**
 * How the last fetch ended, and when. Kept free of Android types so the status
 * line can be unit-tested on the JVM.
 */
internal enum class WidgetFetchState { READY, FETCHING, OFFLINE, TIMEOUT, HTTP, NOT_IMAGE, ERROR }

internal data class WidgetFetchRecord(
    val state: WidgetFetchState,
    val detail: String,
    val atMillis: Long,
)
