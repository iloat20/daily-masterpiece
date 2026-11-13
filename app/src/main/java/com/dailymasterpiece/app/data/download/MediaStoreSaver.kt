package com.dailymasterpiece.app.data.download

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.dailymasterpiece.app.data.net.RetryInterceptor
import com.dailymasterpiece.app.data.net.UserAgentInterceptor
import com.dailymasterpiece.app.data.repo.Downloader
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class MediaStoreSaver(private val context: Context) : Downloader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(RetryInterceptor())
        .build()

    override suspend fun save(url: String, fileName: String, onProgress: (Float) -> Unit): Result<Unit> = runCatching {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = response.body ?: error("empty body")
            val contentLength = response.headers["Content-Length"]?.toLongOrNull()
            val total = if (contentLength != null && contentLength > 0) contentLength else body.contentLength().takeIf { it > 0 } ?: -1L

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/每日名画")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("insert failed")
                resolver.openOutputStream(uri)?.use { out -> write(body, out, total, onProgress) } ?: error("no output stream")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "每日名画"
                ).apply { mkdirs() }
                val file = File(dir, fileName)
                file.outputStream().use { out -> write(body, out, total, onProgress) }
                context.contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    ContentValues().apply {
                        put(MediaStore.Images.Media.DATA, file.absolutePath)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    }
                )
            }
            onProgress(1f)
        }
    }

    private fun write(body: okhttp3.ResponseBody, out: java.io.OutputStream, total: Long, onProgress: (Float) -> Unit) {
        body.byteStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            var written = 0L
            var read = input.read(buffer)
            while (read >= 0) {
                out.write(buffer, 0, read)
                written += read
                if (total > 0) onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                read = input.read(buffer)
            }
            out.flush()
        }
    }
}
