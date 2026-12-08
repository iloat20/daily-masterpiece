package com.dailymasterpiece.app.data.content
import android.content.Context
import android.util.Log
import com.dailymasterpiece.app.data.net.NetModule
import com.dailymasterpiece.app.domain.EditionIds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
/**
 * Pulls the editions the manifest names. The whole operation is idempotent and
 * fail-safe: a bad manifest, a checksum mismatch, a truncated download or a
 * payload that fails the shape check all leave the installed years untouched.
 *
 * Several mirrors are tried, in order, because the same branch is reachable
 * from different networks through different hosts: whichever answers first
 * also serves the payloads (the manifest only names the files).
 */
class ContentUpdater(
    private val store: ContentStore,
    private val manifestUrls: List<String>,
    private val client: OkHttpClient = NetModule.shared,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    /** `false` means there was nothing newer to install (or it could not be installed). */
    suspend fun check(force: Boolean = false): Boolean = withContext(dispatcher) {
        val since = now() - store.lastCheck()
        if (!force && since in 0..CHECK_INTERVAL_MS) return@withContext false
        store.markChecked(now())
        runCatching {
            val mirror = newestMirror() ?: return@runCatching false
            val manifest = mirror.manifest
            val exhibitions = fetch(mirror.payload(manifest.exhibitions), MAX_PAYLOAD)
            verify(manifest.exhibitions, exhibitions)
            check(ContentRules.checkExhibitions(exhibitions.decodeToString())) { "exhibitions payload rejected" }
            store.installExhibitions(manifest, exhibitions)
            // 老内容仓库没有 editions：把根三件套当作 2026 那一版。
            val editions = manifest.editions.ifEmpty {
                listOf(ContentEdition(EditionIds.BASE_YEAR, manifest.version, manifest.paintings, manifest.poems))
            }
            var installed = 0
            EditionInstallPlan.plan(manifest.copy(editions = editions), store.installedVersions()).forEach { edition ->
                val paintings = fetch(mirror.payload(edition.paintings), MAX_PAYLOAD)
                val poems = fetch(mirror.payload(edition.poems), MAX_PAYLOAD)
                verify(edition.paintings, paintings)
                verify(edition.poems, poems)
                check(ContentRules.checkPaintings(paintings.decodeToString(), EditionIds.SLOTS_PER_YEAR)) {
                    "paintings payload rejected for ${edition.year}"
                }
                check(ContentRules.checkPoems(poems.decodeToString(), EditionIds.SLOTS_PER_YEAR)) {
                    "poems payload rejected for ${edition.year}"
                }
                store.installEdition(edition, paintings, poems)
                installed++
            }
            // 所有年份都落盘后才认这份清单，半途失败下次还会重试。
            store.markManifestVersion(manifest.version)
            Log.i(TAG, "content ${manifest.version}: $installed edition(s) installed")
            installed > 0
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
