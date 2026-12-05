package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.data.repo.ArtCollection
import com.dailymasterpiece.app.data.repo.ExploreItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The warm-up is what makes an exhibition visible the moment it opens. */
class ExhibitionImageCacheTest {

    private fun work(id: String) = ExploreItem(
        id = id, title = id, artist = "A", imageUrl = "https://example.test/$id.jpg",
        printUrl = "", category = "油画"
    )

    private fun show(month: Int, count: Int) = ArtCollection(
        id = "show-$month", title = "Show $month", note = "note",
        month = month, works = (1..count).map { work("m${month}-$it") }
    )

    /** Bigger than MIN_IMAGE_BYTES and carrying a real JPEG magic header. */
    private val fakeJpeg = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()
    ) + ByteArray(4096) { 1 }

    @Test
    fun keyIsStableAndUrlSpecific() {
        val url = "https://openaccess-cdn.clevelandart.org/1954.393/1954.393_web.jpg"
        val key = ExhibitionImageCache.key(url)
        assertEquals(key, ExhibitionImageCache.key(url))
        assertEquals(48, key.length)
        assertTrue(key.all { it in '0'..'9' || it in 'a'..'f' })
        assertNotEquals(key, ExhibitionImageCache.key("$url?x=1"))
    }

    @Test
    fun coverUrlsSpreadAcrossTheWholeHang() {
        val urls = (1..20).map { "u$it" }
        val covers = ExhibitionImageCache.coverUrls(urls)
        assertEquals(4, covers.size)
        assertEquals("u1", covers.first())
        assertEquals("u20", covers.last())
        assertEquals(covers, covers.distinct())
        // A seven-work show still returns four distinct pictures.
        assertEquals(4, ExhibitionImageCache.coverUrls(urls.take(7)).size)
        assertEquals(3, ExhibitionImageCache.coverUrls(urls.take(3)).size)
    }

    @Test
    fun planPutsThisMonthAndEveryCoverFirst() {
        val shows = (1..12).map { show(it, 30) }
        val plan = ExhibitionImageCache.plan(shows, 11)

        val currentUrls = shows[10].works.map { it.imageUrl }
        assertTrue(
            "this month's whole hang must be in the priority group",
            plan.priority.containsAll(currentUrls)
        )
        // Every show contributes its cover group to the priority list.
        for (s in shows) {
            val covers = ExhibitionImageCache.coverUrls(s.works.map { it.imageUrl })
            assertTrue("${s.id} covers missing", plan.priority.containsAll(covers))
        }
        assertEquals(plan.priority, plan.priority.distinct())
        assertTrue(plan.priority.none { it in plan.rest })
        // The synthetic shows hold 12 x 30 distinct pictures; the full-year
        // plan must eventually cover every one of them.
        assertEquals(12 * 30, (plan.priority + plan.rest).distinct().size)
        assertTrue(plan.priority.size < 12 * 30)
    }

    @Test
    fun planIsNotTruncatedForMeteredLinks() {
        val shows = (1..12).map { show(it, 30) }
        val plan = ExhibitionImageCache.plan(shows, 5)
        assertTrue(plan.priority.containsAll(shows[4].works.map { it.imageUrl }))
        // The network decision is no longer baked into the plan: the cache
        // remembers this complete plan and simply does not run it on data.
        assertTrue(plan.rest.isNotEmpty())
        assertEquals(12 * 30, (plan.priority + plan.rest).distinct().size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun clearDropsOnlyTheRebuildableWallCache() = runTest {
        val root = Files.createTempDirectory("exhibit-clear").toFile()
        try {
            val dir = File(root, "exhibitions/v${ExhibitionImageCache.CACHE_VERSION}").apply { mkdirs() }
            val url = "https://example.test/wall.jpg"
            val file = File(dir, "${ExhibitionImageCache.key(url)}.jpg").apply { writeBytes(fakeJpeg) }
            val cache = ExhibitionImageCache(dir, OkHttpClient(), this, Dispatchers.Unconfined)
            advanceUntilIdle()
            assertTrue(cache.sizeBytes() > 0L)
            assertNotNull(cache.cached(url))

            cache.clear()
            assertEquals(0L, cache.sizeBytes())
            assertNull(cache.cached(url))
            assertEquals(0, cache.status.value.cached)
            assertFalse("files must be gone", file.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun statusOnlyFlagsPausedWhileSomethingIsStillMissing() {
        assertTrue(ExhibitionImageCache.Status(metered = true, cached = 10, total = 360).paused)
        assertFalse(ExhibitionImageCache.Status(metered = true, cached = 360, total = 360).paused)
        assertFalse(ExhibitionImageCache.Status(metered = false, cached = 10, total = 360).paused)
        assertEquals(350, ExhibitionImageCache.Status(metered = false, cached = 10, total = 360).pending)
        assertEquals(0, ExhibitionImageCache.Status(metered = true, cached = 5, total = 3).pending)
    }

    @Test
    fun cacheUrlKeepsTheDiskRenditionSmallButTheFallbackSharp() {
        val nga = "https://api.nga.gov/iiif/abc/full/!800,800/0/default.jpg"
        val mia = "https://img.artsmia.org/web_objects_cache/100/30/1/mia_1_full.jpg"

        assertEquals(
            "https://api.nga.gov/iiif/abc/full/!640,640/0/default.jpg",
            CommonsImage.cacheUrl(nga, ExhibitionImageCache.CACHE_WIDTH)
        )
        // Mia's _full master is ~16 MB and has no arbitrary-size derivative.
        assertTrue(CommonsImage.cacheUrl(mia, ExhibitionImageCache.CACHE_WIDTH).endsWith("_400.jpg"))
        // With no file on disk the UI still asks the network for more detail.
        assertTrue(
            CommonsImage.candidates(nga, ExhibitionImageCache.FALLBACK_WIDTH).first()
                .contains("!800,800")
        )
        assertEquals(640, ExhibitionImageCache.CACHE_WIDTH)
        assertTrue(ExhibitionImageCache.FALLBACK_WIDTH > ExhibitionImageCache.CACHE_WIDTH)
    }

    /**
     * A fully offline OkHttp interceptor stands in for a museum CDN: the
     * point is that no request may be made at all while metered, and that
     * the remembered plan starts downloading the moment Wi-Fi appears.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun meteredNetworkPausesWarmUpAndWifiResumesIt() = runTest {
        val root = Files.createTempDirectory("exhibit-net").toFile()
        try {
            var requests = 0
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    requests++
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(fakeJpeg.toResponseBody("image/jpeg".toMediaType()))
                        .build()
                }.build()
            val dir = File(root, "exhibitions/v${ExhibitionImageCache.CACHE_VERSION}")
            val cache = ExhibitionImageCache(dir, client, this, Dispatchers.Unconfined)
            val url = "https://api.nga.gov/iiif/abc/full/!800,800/0/default.jpg"

            cache.warm(listOf(url)) // the cache starts conservatively metered
            advanceUntilIdle()
            assertTrue("metered warm-up must stay paused", cache.status.value.paused)
            assertEquals("no request may be made on mobile data", 0, requests)
            assertNull("no file may be written on mobile data", cache.cached(url))

            cache.setMetered(false) // Wi-Fi appears: replay the remembered plan
            advanceUntilIdle()
            assertTrue("Wi-Fi must resume the remembered plan", requests > 0)
            assertNotNull(cache.cached(url))
            assertFalse(cache.status.value.paused)
            assertEquals(0, cache.status.value.pending)
        } finally {
            root.deleteRecursively()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun warmAndWaitReportsWhetherItActuallyRan() = runTest {
        val root = Files.createTempDirectory("exhibit-wait").toFile()
        try {
            var requests = 0
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    requests++
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(fakeJpeg.toResponseBody("image/jpeg".toMediaType()))
                        .build()
                }.build()
            val dir = File(root, "exhibitions/v${ExhibitionImageCache.CACHE_VERSION}")
            val cache = ExhibitionImageCache(dir, client, this, Dispatchers.Unconfined)
            val url = "https://api.nga.gov/iiif/abc/full/!800,800/0/default.jpg"

            assertFalse("metered batch must report that it did not run", cache.warmAndWait(listOf(url)))
            assertEquals(0, requests)

            cache.setMetered(false)
            advanceUntilIdle()
            assertTrue("unmetered batch must report success", cache.warmAndWait(listOf(url)))
            assertTrue(requests > 0)
            assertNotNull(cache.cached(url))
        } finally {
            root.deleteRecursively()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun startupDeletesOrphanTmpFilesLeftByAKilledProcess() = runTest {
        val root = Files.createTempDirectory("exhibit-tmp").toFile()
        try {
            val dir = File(root, "exhibitions/v${ExhibitionImageCache.CACHE_VERSION}").apply { mkdirs() }
            val orphan = File(dir, "dead.tmp").apply { writeBytes(fakeJpeg) }
            ExhibitionImageCache(dir, OkHttpClient(), this, Dispatchers.Unconfined)
            advanceUntilIdle()
            assertFalse("startup must clean half-downloaded .tmp files", orphan.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun looksLikeImageRejectsHtmlAndAcceptsRealHeaders() {
        val dir = Files.createTempDirectory("exhibit-test").toFile()
        try {
            val html = File(dir, "error.html").apply { writeText("<html>403 Forbidden</html>") }
            assertFalse(ExhibitionImageCache.looksLikeImage(html))

            val jpeg = File(dir, "a.jpg").apply {
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3))
            }
            assertTrue(ExhibitionImageCache.looksLikeImage(jpeg))
            assertEquals(".jpg", ExhibitionImageCache.extensionOf(jpeg))

            val png = File(dir, "a.png").apply {
                writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0))
            }
            assertTrue(ExhibitionImageCache.looksLikeImage(png))
            // Coil derives MIME from the extension; a PNG must not be .img.
            assertEquals(".png", ExhibitionImageCache.extensionOf(png))
        } finally {
            dir.deleteRecursively()
        }
    }
}
