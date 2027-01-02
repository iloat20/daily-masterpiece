package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.LouvreIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Louvre hall ships as a bundled index (no live endpoint). The mapping,
 * repository browse/search routing and global-search registry have to behave
 * like every other read-only source.
 */
class LouvreIndexTest {

    private val sample = """
        [{"id":"cl010052603","title":"Vénitienne","artist":"Barbault, Jean","year":"2e tiers du XVIIIe siècle",
          "medium":"toile","size":"0,24 m x 0,18 m","accession":"RF 1948 9",
          "imageUrl":"https://collections.louvre.fr/media/cache/large/0000000021/0000052603/0000135606_OG.JPG",
          "imageWidth":1107,"imageHeight":1500}]
    """.trimIndent()

    @Test
    fun louvreItemMapsIdTitleArtistAndPrintUrl() = runBlocking {
        val item = LouvreIndex.fromJson(sample).browse(1, seed = 1).first()

        assertEquals("louvre-cl010052603", item.id)
        assertEquals("Vénitienne", item.title)
        assertEquals("Barbault, Jean", item.artist)
        assertEquals("https://collections.louvre.fr/media/cache/large/0000000021/0000052603/0000135606_OG.JPG", item.imageUrl)
        assertEquals(item.imageUrl, item.printUrl)
        assertEquals("油画", item.category)
    }

    @Test
    fun emptyIndexIsSilent() = runBlocking {
        assertTrue(LouvreIndex.empty().browse(24).isEmpty())
        assertTrue(LouvreIndex.empty().search("delacroix", 40).isEmpty())
    }

    @Test
    fun louvreBrowseRoutesThroughTheRepository() = runBlocking {
        val index = LouvreIndex.fromJson(
            File("src/main/assets/louvre_paintings.json").readText()
        )
        val dao = FakeExploreDao()
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = dao,
            louvreIndex = index
        )

        val result = repo.browse(ExploreRepository.SOURCE_LOUVRE, 24)

        assertTrue("louvre browse must not be empty", result.items.isNotEmpty())
        assertTrue(result.items.all { it.id.startsWith("${ExploreRepository.SOURCE_LOUVRE}-") })
        assertTrue("browse cards must be persisted so detail can resolve by id",
            dao.store.containsKey(result.items.first().id))
    }

    @Test
    fun louvreSearchHitsDelacroix() = runBlocking {
        val index = LouvreIndex.fromJson(
            File("src/main/assets/louvre_paintings.json").readText()
        )
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = FakeExploreDao(),
            louvreIndex = index
        )

        val result = repo.search(ExploreRepository.SOURCE_LOUVRE, "Delacroix")

        assertTrue("louvre search for Delacroix must hit", result.items.isNotEmpty())
        assertTrue(result.items.all { it.id.startsWith("${ExploreRepository.SOURCE_LOUVRE}-") })
        assertTrue(result.items.any { it.artist.contains("Delacroix", ignoreCase = true) })
    }

    @Test
    fun louvreJoinsTheGlobalSearchRegistryAfterStaedelBeforePushkin() {
        val sources = ExploreRepository.SEARCH_ALL_SOURCES
        assertTrue(sources.contains(ExploreRepository.SOURCE_LOUVRE))
        assertEquals(
            listOf(
                ExploreRepository.SOURCE_STAEDEL,
                ExploreRepository.SOURCE_LOUVRE,
                ExploreRepository.SOURCE_NGL,
                ExploreRepository.SOURCE_PUSHKIN,
                ExploreRepository.SOURCE_WHITNEY,
                ExploreRepository.SOURCE_PINAKOTHEK,
                ExploreRepository.SOURCE_CAPODIMONTE
            ) + ExploreRepository.SEARCH_ONLY_SOURCES,
            sources.dropWhile { it != ExploreRepository.SOURCE_STAEDEL }
        )
    }
}
