package com.dailymasterpiece.app.widget

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.dailymasterpiece.app.data.net.NetModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Fetches the one picture a widget panel needs, without Coil.
 *
 * The widget used to share the UI's Coil loader. Coil keeps a memory cache, a
 * disk cache and a live job registry for the whole process, and a widget update
 * runs inside a short broadcast window: the request could be cancelled with the
 * session (leaving a placeholder panel), and the singleton could already be
 * holding a bitmap for a different size. A widget draws one 1000px JPEG once a
 * day, so a plain blocking call over the shared OkHttp client is both
 * predictable and free of that state — and it can try every candidate URL the
 * screen would try, which is what makes a blocked host recoverable.
 */
internal object WidgetImage {

    /** Decoded longest edge. The caption panel is at most ~640dp wide. */
    private const val MAX_PX = 1200

    /** A 1000px derivative is well under this; the cap only guards a bad URL. */
    private const val MAX_BYTES = 16L * 1024 * 1024

    private val client by lazy {
        // A broadcast-delivered update only has about ten seconds before the
        // system reclaims it, so one candidate may not spend more than this;
        // a failed broadcast is re-queued as expedited work by the receiver.
        NetModule.shared.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    /** Null when no candidate answered; the caller then keeps the placeholder. */
    suspend fun fetch(candidates: List<String>): Bitmap? = withContext(Dispatchers.IO) {
        for (url in candidates) {
            val bitmap = runCatching { download(url) }.getOrNull()
            if (bitmap != null) return@withContext bitmap
        }
        Log.w(TAG, "no candidate url answered: ${candidates.firstOrNull()}")
        null
    }

    private fun download(url: String): Bitmap? {
        val response = client.newCall(Request.Builder().url(url).build()).execute()
        return response.use { r ->
            if (!r.isSuccessful) return@use null
            val length = r.body.contentLength()
            if (length > MAX_BYTES) return@use null
            decode(r.body.bytes())
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        // Halve the decode while the long edge is still twice MAX_PX: the
        // 12 000px NGA scans are the reason a full decode is not free.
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

    private const val TAG = "WidgetImage"
}
