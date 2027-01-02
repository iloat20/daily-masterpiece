package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.NationalGalleryIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The National Gallery (London) hall ships as a bundled index (no live endpoint).
 * The mapping, repository browse/search routing and global-search registry
 * behave like every other read-only source.
 */
class NglIndexTest {

    private val sample = """
        [{"id":"L10","title":"Blessing Redeemer","artist":"Fra Angelico","year":"About 1423",
          "medium":"Tempera on wood","size":"28 × 22 cm","accession":"L10",
          "imageUrl":"https://www.nationalgallery.org.uk/media/ozbbq04s/l-0010-00-000008-web-g-hd.jpg?rmode=max&width=1200&height=1200&v=1dbcbc887455fd0",
          "imageWidth":949,"imageHeight":1200}]
    """.trimIndent()

    @Test
    fun nglItemMapsIdTitleArtistAndPrintUrl() = runBlocking {
        val item = NationalGalleryIndex.fromJson(sample).browse(1, seed = 1).first()

        assertEquals("ngl-L10", item.id)
        assertEquals("Blessing Redeemer", item.title)
        assertEquals("Fra Angelico", item.artist)
        assertEquals("https://www.nationalgallery.org.uk/media/ozbbq04s/l-0010-00-000008-web-g-hd.jpg?rmode=max&width=1200&height=1200&v=1dbcbc887455fd0", item.imageUrl)
        assertEquals(item.imageUrl, item.printUrl)
        assertEquals("油画", item.category)
    }

    @Test
    fun emptyIndexIsSilent() = runBlocking {
        assertTrue(NationalGalleryIndex.empty().browse(24).isEmpty())
        assertTrue(NationalGalleryIndex.empty().search("van gogh", 40).isEmpty())
    }

    @Test
    fun nglBrowseRoutesThroughTheRepository() = runBlocking {
        val index = NationalGalleryIndex.fromJson(
            File("src/main/assets/nationalgallery_paintings.json").readText()
        )
        val dao = FakeExploreDao()
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = dao,
            nationalGalleryIndex = index
        )

        val result = repo.browse(ExploreRepository.SOURCE_NGL, 24)

        assertTrue("ngl browse must not be empty", result.items.isNotEmpty())
        assertTrue(result.items.all { it.id.startsWith("${ExploreRepository.SOURCE_NGL}-") })
        assertTrue("browse cards must be persisted so detail can resolve by id",
            dao.store.containsKey(result.items.first().id))
    }

    @Test
    fun nglSearchHitsVanGogh() = runBlocking {
        val index = NationalGalleryIndex.fromJson(
            File("src/main/assets/nationalgallery_paintings.json").readText()
        )
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = FakeExploreDao(),
            nationalGalleryIndex = index
        )

        val result = repo.search(ExploreRepository.SOURCE_NGL, "van Gogh")

        assertTrue("ngl search for van Gogh must hit", result.items.isNotEmpty())
        assertTrue(result.items.all { it.id.startsWith("${ExploreRepository.SOURCE_NGL}-") })
        assertTrue(result.items.any { it.artist.contains("van Gogh", ignoreCase = true) })
    }

    @Test
    fun nglJoinsTheGlobalSearchRegistryBetweenLouvreAndPushkin() {
        val sources = ExploreRepository.SEARCH_ALL_SOURCES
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
