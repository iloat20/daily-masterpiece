package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.WgaIndex
import com.dailymasterpiece.app.domain.Museums
import com.dailymasterpiece.app.ui.common.Wings
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Sixteen famous museums indexed for global search only from the Web Gallery
 * of Art catalogue (Hermitage, Prado, Uffizi, Berlin, Orsay, KHM, Thyssen,
 * Accademia, Pitti, Dresden, Brera, MFA Boston, Borghese, Art Institute of
 * Chicago, Mauritshuis, Van Gogh Museum). They deliberately have no museum
 * door; search finds their works and detail pages link back to WGA, whose
 * reproductions are personal-study only.
 */
class WgaIndexTest {

    private fun load() = File("src/main/assets/wga_paintings.json").readText()
    private fun repo() = ExploreRepository(
        api = FakeClevelandApi(emptyMap()), dao = FakeExploreDao(), wgaIndex = WgaIndex.fromJson(load())
    )

    @Test
    fun assetCoversEverySearchOnlyMuseumWithVerifiedWgaImages() = runBlocking {
        val index = WgaIndex.fromJson(load())
        assertEquals(ExploreRepository.SEARCH_ONLY_SOURCES, WgaIndex.SOURCES)
        assertEquals(16, ExploreRepository.SEARCH_ONLY_SOURCES.size)
        var total = 0
        for (source in ExploreRepository.SEARCH_ONLY_SOURCES) {
            val items = index.browse(source, 10_000)
            assertTrue("$source must hold at least 60 works", items.size >= 60)
            total += items.size
            assertTrue("$source ids must carry its own prefix", items.all { it.id.startsWith("$source-") })
            assertTrue("$source images must come from wga.hu", items.all { it.imageUrl.startsWith("https://www.wga.hu/art/") })
            assertTrue("$source records need a title and artist", items.all { it.title.isNotBlank() && it.artist.isNotBlank() })
            assertTrue("$source works are oil paintings", items.all { it.category == "油画" })
            assertEquals(items.size, items.map { it.id }.distinct().size)
            assertEquals(items.size, items.map { it.imageUrl }.distinct().size)
            assertTrue("$source detail pages must rebuild their WGA artwork URL", items.all {
                val url = Museums.sourceUrlFor(it.id).orEmpty()
                url.startsWith("https://www.wga.hu/html/") && url.endsWith(".html")
            })
        }
        assertTrue("expected more than 3,000 works, got $total", total >= 3_000)
    }

    @Test
    fun everySearchOnlyMuseumMapsToItsNameRightsAndWgaLink() {
        val expected = mapOf(
            "hermitage" to Museums.HERMITAGE, "prado" to Museums.PRADO, "uffizi" to Museums.UFFIZI,
            "smb" to Museums.SMB, "orsay" to Museums.ORSAY, "khm" to Museums.KHM,
            "thyssen" to Museums.THYSSEN, "accademia" to Museums.ACCADEMIA, "pitti" to Museums.PITTI,
            "dresden" to Museums.DRESDEN, "brera" to Museums.BRERA, "mfa" to Museums.MFA,
            "borghese" to Museums.BORGHESE, "artic" to Museums.ARTIC, "mauritshuis" to Museums.MAURITSHUIS,
            "vangogh" to Museums.VANGOGH
        )
        assertEquals(ExploreRepository.SEARCH_ONLY_SOURCES.toSet(), expected.keys)
        for ((source, museum) in expected) {
            val id = "$source-t.tiziano.10.3.4paul3"
            assertEquals(museum, Museums.forId(id))
            assertEquals("Web Gallery of Art 图像 · 仅个人研习", Museums.rightsForId(id))
            assertFalse(Museums.isOpenAccess(id))
            assertEquals("https://www.wga.hu/html/t/tiziano/10/3/4paul3.html", Museums.sourceUrlFor(id))
            assertFalse(Museums.shortName(museum).isBlank())
            assertTrue(Museums.shortName(museum) != "OPEN ACCESS")
        }
    }

    @Test
    fun browseAndSearchWorkThroughTheRepository() = runBlocking {
        val repo = repo()
        val browse = repo.browse(ExploreRepository.SOURCE_PRADO, 24)
        assertTrue(browse.items.isNotEmpty())
        assertTrue(browse.items.all { it.id.startsWith("${ExploreRepository.SOURCE_PRADO}-") })
        val artist = browse.items.first().artist
        val hit = repo.search(ExploreRepository.SOURCE_PRADO, artist)
        assertTrue("Prado search for $artist must hit", hit.items.isNotEmpty())
        assertTrue(hit.items.all { it.id.startsWith("${ExploreRepository.SOURCE_PRADO}-") })
    }

    @Test
    fun chineseArtistAliasesHitTheNewMuseums() = runBlocking {
        val repo = repo()
        val cases = listOf(
            ExploreRepository.SOURCE_UFFIZI to "波提切利",
            ExploreRepository.SOURCE_UFFIZI to "达芬奇",
            ExploreRepository.SOURCE_PRADO to "委拉斯开兹",
            ExploreRepository.SOURCE_ORSAY to "莫奈",
            ExploreRepository.SOURCE_VANGOGH to "梵高",
            ExploreRepository.SOURCE_MAURITSHUIS to "维米尔",
            ExploreRepository.SOURCE_KHM to "勃鲁盖尔",
            ExploreRepository.SOURCE_ACCADEMIA to "贝利尼",
            ExploreRepository.SOURCE_BORGHESE to "卡拉瓦乔",
            ExploreRepository.SOURCE_HERMITAGE to "伦勃朗",
            ExploreRepository.SOURCE_SMB to "丢勒",
            ExploreRepository.SOURCE_DRESDEN to "丢勒"
        )
        for ((source, alias) in cases) {
            val result = repo.search(source, alias)
            assertTrue("$alias must hit $source", result.items.isNotEmpty())
            assertTrue(result.items.all { it.id.startsWith("$source-") })
        }
    }

    @Test
    fun searchOnlyMuseumsJoinGlobalSearchWithoutMuseumDoors() = runBlocking {
        val searchOnly = ExploreRepository.SEARCH_ONLY_SOURCES
        assertTrue("search-only halls must not own a door", searchOnly.none { key -> Wings.all.any { it.key == key } })
        assertEquals(Wings.all.map { it.key } + searchOnly, ExploreRepository.SEARCH_ALL_SOURCES)
        val final = repo().searchAll("提香").last()
        assertTrue("global search must include the search-only Prado", final.items.any { it.id.startsWith("${ExploreRepository.SOURCE_PRADO}-") })
        assertTrue(final.items.all { it.id.substringBefore('-') in ExploreRepository.SEARCH_ALL_SOURCES })
    }
}
