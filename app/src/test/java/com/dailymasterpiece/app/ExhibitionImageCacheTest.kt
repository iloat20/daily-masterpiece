package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.data.repo.ArtCollection
import com.dailymasterpiece.app.data.repo.ExploreItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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
        val plan = ExhibitionImageCache.plan(shows, 11, metered = false)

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
        // The thematic dataset hangs 12 x 30 = 360 distinct pictures; an
        // unmetered warm-up must eventually cover every one of them.
        assertEquals(12 * 30, (plan.priority + plan.rest).distinct().size)
        assertTrue(plan.priority.size < 12 * 30)
    }

    @Test
    fun meteredPlanStillCoversEveryCardButSkipsTheDeepRows() {
        val shows = (1..12).map { show(it, 30) }
        val plan = ExhibitionImageCache.plan(shows, 5, metered = true)
        assertTrue(plan.rest.isEmpty())
        assertTrue(plan.priority.containsAll(shows[4].works.map { it.imageUrl }))
        assertTrue(plan.priority.size < 12 * 30)
    }

    @Test
    fun looksLikeImageRejectsHtmlAndAcceptsRealHeaders() {
        val dir = java.nio.file.Files.createTempDirectory("exhibit-test").toFile()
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
