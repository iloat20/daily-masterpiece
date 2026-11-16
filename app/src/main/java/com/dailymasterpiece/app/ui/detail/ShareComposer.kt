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
            val card = ShareCard.render(painting, poem, palette, artwork, LocalDate.now())
            val file = File(dir, "dailymasterpiece-${painting.id}.jpg")
            FileOutputStream(file).use { out ->
                card.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            card.recycle()
            artwork?.recycle()
            file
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
     */
    private fun loadArtwork(painting: Painting): Bitmap? {
        val bytes = CommonsImage.candidates(painting.commonsUrl, ShareCard.WIDTH)
            .firstNotNullOfOrNull { url -> fetch(url) }
            ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth.coerceAtLeast(bounds.outHeight), 1600)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }.getOrNull()
    }

    private fun fetch(url: String): ByteArray? = try {
        NetModule.shared.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (response.isSuccessful) response.body.bytes() else null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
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
}
