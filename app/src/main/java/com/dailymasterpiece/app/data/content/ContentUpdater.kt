package com.dailymasterpiece.app.data.content
import android.content.Context
import android.util.Log
import com.dailymasterpiece.app.data.net.NetModule
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
/**
 * Pulls the next year of content. The whole operation is idempotent and
 * fail-safe: a bad manifest, a checksum mismatch, a truncated download or a
 * payload that fails the shape check all leave the installed bundle untouched.
 *
 * Several mirrors are tried, in order, because the same branch is reachable
 * from different networks through different hosts: whichever answers first
 * also serves the three payloads (the manifest only names the files), so a
 * CDN that is fast in one country and blocked in another never strands the app.
 */
class ContentUpdater(
    private val store: ContentStore,
    private val manifestUrls: List<String>,
    private val client: OkHttpClient = NetModule.shared,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    /** `false` means the installed year is already current (or could not be improved). */
    suspend fun check(force: Boolean = false): Boolean = withContext(dispatcher) {
        val since = now() - store.lastCheck()
        if (!force && since in 0..CHECK_INTERVAL_MS) return@withContext false
        store.markChecked(now())
        runCatching {
            val mirror = newestMirror() ?: return@runCatching false
            val manifest = mirror.manifest
            val paintings = fetch(mirror.payload(manifest.paintings), MAX_PAYLOAD)
            val poems = fetch(mirror.payload(manifest.poems), MAX_PAYLOAD)
            val exhibitions = fetch(mirror.payload(manifest.exhibitions), MAX_PAYLOAD)
            verify(manifest.paintings, paintings)
            verify(manifest.poems, poems)
            verify(manifest.exhibitions, exhibitions)
            val expected = ContentRules.checkPaintings(paintings.decodeToString())
            check(expected) { "paintings payload rejected" }
            check(ContentRules.checkPoems(poems.decodeToString())) { "poems payload rejected" }
            check(ContentRules.checkExhibitions(exhibitions.decodeToString())) { "exhibitions payload rejected" }
            store.install(manifest, paintings, poems, exhibitions)
            Log.i(TAG, "content ${manifest.version} installed from ${mirror.base}")
            true
        }.onFailure { Log.w(TAG, "content check failed: ${it.message}") }.getOrDefault(false)
    }
    private class Mirror(val base: String, val manifest: ContentManifest) {
        fun payload(part: ContentPart): String = base + part.fileName
    }
    /** Highest version across every reachable mirror; `null` when none is newer. */
    private fun newestMirror(): Mirror? {
        var best: Mirror? = null
        manifestUrls.forEach { url ->
            val manifest = runCatching {
                val text = fetch(url, MAX_MANIFEST).decodeToString()
                ContentRules.parseManifest(text) ?: error("manifest rejected at $url")
            }.onFailure { Log.i(TAG, "mirror ${hostOf(url)} unavailable: ${it.message}") }.getOrNull()
                ?: return@forEach
            if (manifest.version <= store.installedVersion()) return@forEach
            val current = best
            if (current == null || manifest.version > current.manifest.version) {
                best = Mirror(url.substringBefore("manifest.json"), manifest)
            }
        }
        return best
    }
    private fun hostOf(url: String): String = url.substringAfter("://").substringBefore('/')
    private fun verify(part: ContentPart, bytes: ByteArray) {
        check(bytes.isNotEmpty()) { "empty payload ${part.fileName}" }
        check(part.bytes <= 0 || bytes.size.toLong() == part.bytes) { "size mismatch ${part.fileName}" }
        check(ContentRules.sha256(bytes) == part.sha256) { "checksum mismatch ${part.fileName}" }
    }
    private fun fetch(url: String, limit: Long): ByteArray {
        require(url.startsWith("https://")) { "content must be https: $url" }
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            val body = response.body ?: throw IOException("no body for $url")
            check(body.contentLength().let { it <= 0 || it <= limit }) { "payload too large: $url" }
            val bytes = body.bytes()
            check(bytes.size.toLong() <= limit) { "payload too large: $url" }
            return bytes
        }
    }
    private companion object {
        const val TAG = "ContentUpdater"
        const val MAX_MANIFEST = 64L * 1024
        const val MAX_PAYLOAD = 16L * 1024 * 1024
        const val CHECK_INTERVAL_MS = 20L * 60 * 60 * 1000
    }
}
