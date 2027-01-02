package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.CapodimonteIndex
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.domain.Museums
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Bundled index of the Museo Nazionale di Capodimonte (Naples), built from the
 * Web Gallery of Art catalogue because the museum's own site and Wikimedia
 * Commons are unreachable from the build network. Every record carries a WGA
 * artwork page and image URL; WGA material is personal/educational use only,
 * so the museum is not open access and links back to the WGA page.
 */
class CapodimonteIndexTest {

    private fun load() = File("src/main/assets/capodimonte_paintings.json").readText()

    @Test
    fun assetKeepsVerifiedWgaImagesAndPageLinks() {
        val items = runBlocking { CapodimonteIndex.fromJson(load()).browse(Int.MAX_VALUE) }
        assertTrue("capodimonte index is empty", items.size >= 60)
        assertTrue(items.all { it.id.startsWith("${ExploreRepository.SOURCE_CAPODIMONTE}-") })
        assertTrue(items.all { it.imageUrl.startsWith("https://www.wga.hu/art/") })
        assertTrue(items.all { it.title.isNotBlank() && it.artist.isNotBlank() })
        assertTrue(items.all { it.category == "油画" })
        assertEquals(items.size, items.map { it.id }.distinct().size)
        assertEquals(items.size, items.map { it.imageUrl }.distinct().size)
        // The detail page's source link must rebuild the exact WGA artwork page.
        assertTrue(items.all { item ->
            val page = Museums.sourceUrlFor(item.id).orEmpty()
            page.startsWith("https://www.wga.hu/html/") && page.endsWith(".html")
        })
        val bellini = items.single { it.artist == "Giovanni Bellini" }
        assertEquals(
            "https://www.wga.hu/html/b/bellini/giovanni/1480-89/100tran.html",
            Museums.sourceUrlFor(bellini.id)
        )
    }

    @Test
    fun artistNamesAndChineseAliasesResolve() = runBlocking {
        val index = CapodimonteIndex.fromJson(load())
        val titian = index.search("Titian", 40)
        assertTrue("Titian must be indexed", titian.isNotEmpty())
        assertTrue(titian.all { it.artist == "Titian" })
        assertTrue(index.search("Caravaggio", 40).isNotEmpty())
        assertTrue(index.search("Bruegel", 40).isNotEmpty())
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = FakeExploreDao(),
            capodimonteIndex = index
        )
        assertTrue("Chinese alias 提香 must hit Capodimonte", repo.search(ExploreRepository.SOURCE_CAPODIMONTE, "提香").items.isNotEmpty())
    }

    @Test
    fun browseAndSearchResolveThroughTheRepository() = runBlocking {
        val dao = FakeExploreDao()
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = dao,
            capodimonteIndex = CapodimonteIndex.fromJson(load())
        )
        val browse = repo.browse(ExploreRepository.SOURCE_CAPODIMONTE, 24)
        assertTrue("capodimonte browse must not be empty", browse.items.isNotEmpty())
        assertTrue(browse.items.all { it.id.startsWith("${ExploreRepository.SOURCE_CAPODIMONTE}-") })
        assertTrue(
            "browse cards must be persisted so detail can resolve by id",
            dao.store.containsKey(browse.items.first().id)
        )
        val artist = browse.items.first().artist
        val hit = repo.search(ExploreRepository.SOURCE_CAPODIMONTE, artist)
        assertTrue("capodimonte search for $artist must hit", hit.items.isNotEmpty())
        assertTrue(hit.items.all { it.id.startsWith("${ExploreRepository.SOURCE_CAPODIMONTE}-") })
    }

    @Test
    fun capodimonteIsTheTwentiethHallInGlobalSearch() {
        val sources = ExploreRepository.SEARCH_ALL_SOURCES
        // The 20 door halls come first; the search-only WGA halls follow.
        assertEquals(19, sources.indexOf(ExploreRepository.SOURCE_CAPODIMONTE))
        assertEquals(20, sources.take(20).size)
        assertTrue(ExploreRepository.SEARCH_ONLY_SOURCES.none { it in sources.take(20) })
    }

    @Test
    fun museumRightsBadgeAndWingArePersonalStudyOnly() {
        val id = "capodimonte-t.tiziano.10.3.4paul3"
        assertEquals(Museums.CAPODIMONTE, Museums.forId(id))
        assertFalse(Museums.isOpenAccess(id))
        assertEquals("Web Gallery of Art 图像 · 仅个人研习", Museums.rightsForId(id))
        assertEquals("CAPODIMONTE", Museums.shortName(Museums.CAPODIMONTE))
        assertEquals("capodimonte", com.dailymasterpiece.app.domain.Discovery.wingOf(Museums.CAPODIMONTE))
    }
}
