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
    private val client by lazy {
        NetModule.shared.newBuilder().readTimeout(90, TimeUnit.SECONDS).followRedirects(true).followSslRedirects(true)
            .build() }
    override suspend fun save(url: String, fileName: String, onProgress: (Float) -> Unit): Result<Unit> = try {
        withContext(Dispatchers.IO) { download(url, fileName, onProgress) }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e) }
    override suspend fun saveJpeg(bytes: ByteArray, fileName: String): Result<Unit> = try {
        withContext(Dispatchers.IO) {
            toGallery(fileName, JPEG) { out -> out.write(bytes) } }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e) }
    private fun download(url: String, fileName: String, onProgress: (Float) -> Unit) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = response.body
            val contentLength = response.headers["Content-Length"]?.toLongOrNull()
            val total = if (contentLength != null && contentLength > 0) contentLength else body.contentLength().takeIf { it > 0 } ?: -1L
            val input = body.byteStream()
            val head = ByteArray(ImageHeader.SNIFF_BYTES)
            var filled = 0
            while (filled < head.size) {
                val n = input.read(head, filled, head.size - filled)
                if (n < 0) break
                filled += n }
            val mime = ImageHeader.mime(head, filled) ?: error("响应不是图片")
            val name = withExtension(fileName, mime)
            toGallery(name, mime) { out ->
                out.write(head, 0, filled)
                write(input, out, total, filled.toLong(), onProgress) }
            onProgress(1f) } }
    private fun toGallery(fileName: String, mime: String, write: (java.io.OutputStream) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/每日一画")
                put(MediaStore.Images.Media.IS_PENDING, 1) }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("insert failed")
            try {
                resolver.openOutputStream(uri)?.use(write) ?: error("no output stream")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                try { resolver.delete(uri, null, null) } catch (_: Exception) { /* best effort */ }
                throw e }
        } else {
            val dir = File( Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "每日一画"
            ).apply { mkdirs() }
            val file = File(dir, fileName)
            try {
                file.outputStream().use(write)
                checkNotNull( context.contentResolver.insert( MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    ContentValues().apply {
                        put(MediaStore.Images.Media.DATA, file.absolutePath)
                        put(MediaStore.Images.Media.MIME_TYPE, mime) }
                ) ) { "MediaStore insert failed" }
            } catch (e: Exception) {
                // 老系统没有 IS_PENDING，失败时自己把半截文件收走。
                file.delete()
                throw e } } }
    private fun write( input: java.io.InputStream, out: java.io.OutputStream, total: Long, already: Long, onProgress: (Float) -> Unit
    ) {
        input.use { stream ->
            val buffer = ByteArray(64 * 1024)
            var written = already
            var read = stream.read(buffer)
            while (read >= 0) {
                out.write(buffer, 0, read)
                written += read
                if (total > 0) onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                read = stream.read(buffer) }
            out.flush() } }
    private fun withExtension(fileName: String, mime: String): String {
        val ext = ImageHeader.extension(mime)
        val base = fileName.substringBeforeLast('.', fileName)
        return base + ext }
    private companion object {
        const val JPEG = "image/jpeg" } }
