package com.dailymasterpiece.app.data.download

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.dailymasterpiece.app.data.net.NetModule
import com.dailymasterpiece.app.data.repo.Downloader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class MediaStoreSaver(private val context: Context) : Downloader, CardSaver {
    // Downloads are large, so only the read timeout differs from the shared
    // museum client; the pool and threads are reused.
    private val client by lazy {
        NetModule.shared.newBuilder()
            .readTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    override suspend fun save(url: String, fileName: String, onProgress: (Float) -> Unit): Result<Unit> = try {
        // OkHttp.execute() and MediaStore writes are blocking. Called from
        // viewModelScope (Main), they used to freeze the UI until ANR.
        withContext(Dispatchers.IO) { download(url, fileName, onProgress) }
        Result.success(Unit)
    } catch (e: CancellationException) {
        // runCatching used to wrap cancellation into Result.failure, so the
        // ViewModel reset its state and the coroutine never completed cleanly.
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * The share card is already a JPEG in memory; the only thing it needs from
     * the gallery is the same row the downloaded artwork gets, so the two paths
     * share [toGallery] and keep identical pending-row cleanup.
     */
    override suspend fun saveJpeg(bytes: ByteArray, fileName: String): Result<Unit> = try {
        withContext(Dispatchers.IO) {
            toGallery(fileName, JPEG) { out -> out.write(bytes) }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun download(url: String, fileName: String, onProgress: (Float) -> Unit) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            // OkHttp 5 types Response.body as non-null; check() still guards
            // the status code, so the elvis of old versions is gone.
            val body = response.body
            val contentLength = response.headers["Content-Length"]?.toLongOrNull()
            val total = if (contentLength != null && contentLength > 0) contentLength else body.contentLength().takeIf { it > 0 } ?: -1L
            // The 原图 download follows whatever the master actually is. 故宫
            // answers a PNG while labelling it image/jpeg, so the format has to
            // come from the bytes: saving a PNG as `.jpg` and tagging it
            // image/jpeg leaves a file the gallery will not open.
            val input = body.byteStream()
            val head = ByteArray(SNIFF_BYTES)
            var filled = 0
            while (filled < head.size) {
                val n = input.read(head, filled, head.size - filled)
                if (n < 0) break
                filled += n
            }
            val mime = sniff(head, filled)
            val name = withExtension(fileName, mime)
            toGallery(name, mime) { out ->
                out.write(head, 0, filled)
                write(input, out, total, filled.toLong(), onProgress)
            }
            onProgress(1f)
        }
    }

    /** Publishes one picture into `Pictures/每日一画/`, whichever API level needs it. */
    private fun toGallery(fileName: String, mime: String, write: (java.io.OutputStream) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/每日一画")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("insert failed")
            try {
                resolver.openOutputStream(uri)?.use(write) ?: error("no output stream")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                // A failed write used to leave an invisible IS_PENDING row
                // (orphan file) in the gallery forever.
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "每日一画"
            ).apply { mkdirs() }
            val file = File(dir, fileName)
            file.outputStream().use(write)
            context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                ContentValues().apply {
                    put(MediaStore.Images.Media.DATA, file.absolutePath)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                }
            )
        }
    }

    private fun write(
        input: java.io.InputStream,
        out: java.io.OutputStream,
        total: Long,
        already: Long,
        onProgress: (Float) -> Unit
    ) {
        input.use { stream ->
            val buffer = ByteArray(64 * 1024)
            var written = already
            var read = stream.read(buffer)
            while (read >= 0) {
                out.write(buffer, 0, read)
                written += read
                if (total > 0) onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                read = stream.read(buffer)
            }
            out.flush()
        }
    }

    /**
     * The real format, from the leading bytes. Every branch of [CommonsImage]
     * answers a raster image, so an unknown head falls back to JPEG rather than
     * failing a download over a header nobody trusts.
     */
    private fun sniff(head: ByteArray, n: Int): String = when {
        n >= 4 && head[0] == 0x89.toByte() && head[1] == 0x50.toByte() &&
            head[2] == 0x4E.toByte() && head[3] == 0x47.toByte() -> "image/png"
        n >= 3 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() &&
            head[2] == 0xFF.toByte() -> "image/jpeg"
        n >= 6 && head[0] == 'G'.code.toByte() && head[1] == 'I'.code.toByte() &&
            head[2] == 'F'.code.toByte() -> "image/gif"
        n >= 4 && head[0] == 'R'.code.toByte() && head[1] == 'I'.code.toByte() &&
            head[2] == 'F'.code.toByte() && head[3] == 'F'.code.toByte() -> "image/webp"
        else -> JPEG
    }

    private fun withExtension(fileName: String, mime: String): String {
        val ext = when (mime) {
            "image/png" -> ".png"
            "image/webp" -> ".webp"
            "image/gif" -> ".gif"
            else -> ".jpg"
        }
        val base = fileName.substringBeforeLast('.', fileName)
        return base + ext
    }

    private companion object {
        const val JPEG = "image/jpeg"
        const val SNIFF_BYTES = 8
    }
}
