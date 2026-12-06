package com.dailymasterpiece.app.ui.detail
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.core.content.FileProvider
import com.dailymasterpiece.app.R
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.img.DailyImageCache
import com.dailymasterpiece.app.ui.theme.GoogleSansTypefaces
import com.dailymasterpiece.app.ui.theme.ThemeColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.time.Clock
import java.time.LocalDate
interface ShareCardMaker {
    suspend fun compose(painting: Painting, poem: Poem?, palette: ThemeColors): File }
class ShareComposer(
    private val context: Context,
    private val client: OkHttpClient,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ShareCardMaker {
    private val dir: File by lazy { File(context.cacheDir, "share").apply { mkdirs() } }
    /** 分享卡右下角用的标识：启动图标那笔真实墨环，裁到墨迹边界，只留环本身。 */
    private val mark: Bitmap? by lazy { loadMark() }
    override suspend fun compose(painting: Painting, poem: Poem?, palette: ThemeColors): File =
        withContext(Dispatchers.IO) {
            prune()
            val artwork = loadArtwork(painting)
            try {
                val card = ShareCard.render( painting, poem, palette, artwork, LocalDate.now(clock), regular = GoogleSansTypefaces.regular(context), bold = GoogleSansTypefaces.bold(context), mark = mark )
                try {
                    val file = File(dir, "dailymasterpiece-${painting.id}.jpg")
                    FileOutputStream(file).use { out ->
                        card.compress(Bitmap.CompressFormat.JPEG, 92, out) }
                    file
                } finally {
                    card.recycle() }
            } finally {
                artwork?.recycle() } }
    fun shareIntent(file: File, painting: Painting, poem: Poem?): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val caption = buildString {
            append("《${painting.title}》")
            append("，").append(painting.artist)
            if (painting.year.isNotBlank()) append("，").append(painting.year)
            append("。")
            if (poem != null && poem.line.isNotBlank()) {
                append("\n\n“").append(poem.line).append("”")
                append(" —— ").append(poem.dynasty).append("·").append(poem.author) }
            append("\n\n每日一画") }
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri("card", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
    private fun loadMark(): Bitmap? {
        val src = try {
            BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher_foreground)
        } catch (e: Exception) {
            Log.w("ShareComposer", "mark decode failed", e)
            null } ?: return null
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((pixels[row + x] ushr 24) > 8) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y } } }
        if (maxX < minX || maxY < minY) return src
        return Bitmap.createBitmap(src, minX, minY, maxX - minX + 1, maxY - minY + 1).also {
            if (it !== src) src.recycle() } }
    private fun loadArtwork(painting: Painting): Bitmap? {        DailyImageCache.cachedFile(context, painting.commonsUrl)?.let { cached ->
            decodeSampled(cached)?.let { return it } }
        val temp = File(dir, "share-src-${painting.id}-${System.nanoTime()}.img")
        return try {
            val downloaded = CommonsImage.candidates(painting.commonsUrl, ShareCard.WIDTH)
                .firstNotNullOfOrNull { url -> if (fetch(url, temp)) temp else null } ?: return null
            decodeSampled(downloaded)
        } finally {
            temp.delete() } }
    private fun fetch(url: String, target: File): Boolean = try {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return false
            response.body.byteStream().use { input ->
                FileOutputStream(target).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var written = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        written += read
                        if (written > MAX_SHARE_BYTES) return false
                        out.write(buffer, 0, read) } } }
            target.length() > 0L }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false }
    private fun decodeSampled(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth.coerceAtLeast(bounds.outHeight), 1600)
            inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, options) }.getOrNull() }
    private fun sampleSize(longest: Int, target: Int): Int {
        var sample = 1
        while (longest / (sample * 2) >= target) sample *= 2
        return sample }
    private fun prune() {
        val cutoff = clock.millis() - 24L * 60 * 60 * 1000
        try {
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.lastModified() < cutoff) f.delete() }
        } catch (e: Exception) {
            Log.w("ShareComposer", "prune failed", e) } }
    private companion object {
        const val MAX_SHARE_BYTES = 32L * 1024 * 1024 } }
