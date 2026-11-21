package com.dailymasterpiece.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.net.NetModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Bump when [WidgetArt.photo]/[WidgetArt.wall] output or the panel geometry
 * changes, and when this store's on-disk layout changes: the crop and the
 * source file are both keyed by it, so an unbumped install would keep serving
 * bitmaps baked by the previous build.
 *
 * 6 moved the download out of `provideGlance` and into the worker, and changed
 * the cache from "one crop per size" to "one source per painting plus a crop
 * per size".
 */
internal const val WIDGET_RENDER_VERSION = 6

/**
 * The painting's source bytes on disk, and the only place the widget network
 * request lives.
 *
 * The widget used to download inside `provideGlance`, which meant the launcher
 * showed nothing until the request, the decode and the crop had all finished —
 * and a slow host (V&A answers a 145 KB JPEG in 12–20 s from this network)
 * blew the 10 s call timeout and left the panel on its placeholder. Fetching
 * here, from [WidgetUpdateWorker], gives the request a worker's budget instead
 * of a broadcast's, and leaves the composition with a pure disk read.
 */
internal object WidgetImageStore {

    /** The widget asks for a 1000px derivative; panels are at most ~640dp wide. */
    const val SOURCE_PX = 1000

    /** Decoded longest edge, whatever the host actually served. */
    private const val MAX_PX = 1200

    /** A 1000px JPEG is well under this; the cap only guards a bad URL. */
    private const val MAX_BYTES = 16L * 1024 * 1024

    /** One fetch at a time: placement, a resize and the nightly run collide. */
    private val mutex = Mutex()

    private val client by lazy {
        // A worker has minutes, not the ~10 s a widget broadcast is given, so
        // the budget is deliberately larger than the old one. The shared
        // client's RetryInterceptor still replays transient failures inside it.
        NetModule.shared.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private fun dir(context: Context): File = File(context.cacheDir, "widget").apply { mkdirs() }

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
     * Downloads the source unless it is already cached. True when the bytes are
     * on disk afterwards, so the caller knows whether to schedule another try.
     *
     * A pre-warmed file for the same painting is promoted instead of fetched:
     * that is the path the midnight flip takes, and it is disk-only.
     */
    suspend fun ensure(context: Context, paintingId: Int, url: String): Boolean =
        withContext(Dispatchers.IO) {
            if (hasSource(context, paintingId)) return@withContext true
            mutex.withLock {
                if (hasSource(context, paintingId)) return@withContext true
                val target = sourceFile(context, paintingId)
                val warmed = prewarmFile(context, paintingId)
                if (warmed.isFile && warmed.length() > 0L && warmed.renameTo(target)) {
                    pruneOthers(context, paintingId)
                    return@withContext true
                }
                if (warmed.isFile) runCatching { warmed.delete() }
                for (candidate in CommonsImage.widgetCandidates(url, SOURCE_PX)) {
                    if (download(candidate, target)) {
                        // Only today's painting is ever on screen; keeping the
                        // previous days' sources would grow the cache by ~200 KB
                        // per day for the life of the install.
                        pruneOthers(context, paintingId)
                        return@withContext true
                    }
                }
                Log.w(TAG, "no candidate url answered for painting $paintingId")
                false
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
            mutex.withLock {
                if (hasSource(context, paintingId) || hasPrewarm(context, paintingId)) {
                    return@withContext true
                }
                val target = prewarmFile(context, paintingId)
                for (candidate in CommonsImage.widgetCandidates(url, SOURCE_PX)) {
                    if (download(candidate, target)) {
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
            }
        }

    /** Null when the file is absent or unreadable; a corrupt file is deleted. */
    fun decodeSource(context: Context, paintingId: Int): Bitmap? {
        val file = sourceFile(context, paintingId).takeIf { it.isFile }
            // A pre-warm that the worker has not promoted yet is still the
            // right painting for this id; a render may use it as-is.
            ?: prewarmFile(context, paintingId).takeIf { it.isFile }
            ?: return null
        return runCatching { decode(file.readBytes()) }
            .onFailure { Log.w(TAG, "cached source unreadable for painting $paintingId", it) }
            .getOrNull()
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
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
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /**
     * Streams one candidate into [target] via a `.part` file.
     *
     * Streaming, not `body.bytes()`: the retry interceptor may replay this call,
     * and a single 16 MB spike on a low-end device is exactly the allocation an
     * app with a widget should not make.
     */
    private fun download(url: String, target: File): Boolean {
        val tmp = File(target.parentFile, target.name + ".part")
        var ok = false
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return false
                val declared = response.body.contentLength()
                if (declared > MAX_BYTES) {
                    Log.w(TAG, "refusing a $declared byte body from $url")
                    return false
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
            if (tmp.length() == 0L) return false
            // Temp + rename: the worker and a concurrent render can both be
            // writing, and a reader must never see a half-written file.
            if (!tmp.renameTo(target)) {
                target.delete()
                if (!tmp.renameTo(target)) return false
            }
            ok = true
            return true
        } catch (e: IOException) {
            Log.w(TAG, "candidate failed: $url (${e.message})")
            return false
        } finally {
            if (!ok) runCatching { tmp.delete() }
        }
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
                // they can never be rendered again, and a stale v5 crop of this
                // very painting would otherwise survive the bump. The single
                // `next_` source is tomorrow's pre-warm and must survive.
                val ours = name.startsWith(source) ||
                    (name.startsWith("next_") && name.endsWith(warmSuffix)) ||
                    (name.startsWith(cropPrefix) && name.endsWith(cropSuffix))
                if (!ours) file.delete()
            }
        }
    }

    private const val TAG = "WidgetImageStore"
}
