package com.dailymasterpiece.app.ui.detail

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.net.NetModule
import com.dailymasterpiece.app.ui.theme.GoogleSansTypefaces
import com.dailymasterpiece.app.ui.theme.ThemeColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

/** What the detail screen needs from the card maker; keeps the VM testable. */
interface ShareCardMaker {
    suspend fun compose(painting: Painting, poem: Poem?, palette: ThemeColors): File
}

/**
 * Turns a painting and its verse into a JPEG on disk and hands the system a
 * share intent for it.
 *
 * The photograph is fetched at the card's own budget (1080 wide, decoded to at
 * most ~1600) rather than reusing a thumbnail: a share card that arrives blurry
 * on someone else's phone is worse than no card at all. Every request goes
 * through the app's shared OkHttp client, so it carries the same UA and the same
 * redirect policy as the rest of the museum traffic.
 */
class ShareComposer(private val context: Context) : ShareCardMaker {

    private val dir: File by lazy { File(context.cacheDir, "share").apply { mkdirs() } }

    override suspend fun compose(painting: Painting, poem: Poem?, palette: ThemeColors): File =
        withContext(Dispatchers.IO) {
            prune()
            val artwork = loadArtwork(painting)
            try {
                val card = ShareCard.render(
                    painting, poem, palette, artwork, LocalDate.now(),
                    regular = GoogleSansTypefaces.regular(context),
                    bold = GoogleSansTypefaces.bold(context)
                )
                try {
                    val file = File(dir, "dailymasterpiece-${painting.id}.jpg")
                    FileOutputStream(file).use { out ->
                        card.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    }
                    file
                } finally {
                    // A failed compress (disk full, cancelled share) used to
                    // leave the whole card until the next GC cycle.
                    card.recycle()
                }
            } finally {
                artwork?.recycle()
            }
        }

    fun shareIntent(file: File, painting: Painting, poem: Poem?): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val caption = buildString {
            append("《${painting.title}》")
            append("，").append(painting.artist)
            if (painting.year.isNotBlank()) append("，").append(painting.year)
            append("。")
            if (poem != null && poem.line.isNotBlank()) {
                append("\n\n“").append(poem.line).append("”")
                append(" —— ").append(poem.dynasty).append("·").append(poem.author)
            }
            append("\n\n每日一画")
        }
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            // Both the stream and a ClipData entry: some targets (WeChat among
            // them) only take the grant when the URI is also in the clip.
            clipData = ClipData.newRawUri("card", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * First candidate the network will serve, decoded to a size the card can
     * hold. A missing photograph is not a failure: the card still gets drawn
     * with the empty mount, because the label is worth sharing on its own.
     *
     * The download lands in a temp file rather than `Response.body.bytes()`.
     * Museum masters can be tens of megabytes, and the old path held the whole
     * compressed file plus its decoded bitmap on the heap at the same time —
     * a share on a low-end phone was the app's largest single allocation.
     */
    private fun loadArtwork(painting: Painting): Bitmap? {
        val temp = File(dir, "share-src-${painting.id}-${System.nanoTime()}.img")
        return try {
            val downloaded = CommonsImage.candidates(painting.commonsUrl, ShareCard.WIDTH)
                .firstNotNullOfOrNull { url -> if (fetch(url, temp)) temp else null }
                ?: return null
            decodeSampled(downloaded)
        } finally {
            runCatching { temp.delete() }
        }
    }

    private fun fetch(url: String, target: File): Boolean = try {
        NetModule.shared.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return false
            response.body.byteStream().use { input ->
                FileOutputStream(target).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var written = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        written += read
                        // A candidate that ignores the requested width can be
                        // a 50 MB scan; the card only ever needs 1080px.
                        if (written > MAX_SHARE_BYTES) return false
                        out.write(buffer, 0, read)
                    }
                }
            }
            target.length() > 0L
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    private fun decodeSampled(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth.coerceAtLeast(bounds.outHeight), 1600)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, options) }.getOrNull()
    }

    private fun sampleSize(longest: Int, target: Int): Int {
        var sample = 1
        while (longest / (sample * 2) >= target) sample *= 2
        return sample
    }

    /** One card per painting is re-used; anything older than a day is stale. */
    private fun prune() {
        val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        runCatching {
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.lastModified() < cutoff) f.delete()
            }
        }
    }

    private companion object {
        /** A 1080px card never needs a 50 MB master; cap the temp download. */
        const val MAX_SHARE_BYTES = 32L * 1024 * 1024
    }
}
