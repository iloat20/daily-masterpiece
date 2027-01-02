package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.PushkinIndex
import com.dailymasterpiece.app.data.repo.StaedelIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Städel and Pushkin halls ship as bundled JSON indexes (no live endpoint).
 * The index mapping, the repository browse/search routing and the global-search
 * registry have to behave like every other read-only source.
 */
class StaedelPushkinIndexTest {

    private val staedelSample = """
        [{"id":"42","title":"Villa by the Sea","artist":"Arnold Böcklin","year":"1864",
          "medium":"Oil on canvas","size":"1024 x 722 cm","accession":"1260",
          "imageUrl":"https://cdn.staedelmuseum.de/images/7a/74/1260/thumb-xl.jpg",
          "imageWidth":1024,"imageHeight":722}]
    """.trimIndent()

    private val pushkinSample = """
        [{"id":"78221","title":"Luncheon on the grass","artist":"Claude Monet","year":"1866",
          "medium":"canvas; oil","size":"130×181 cm","accession":"Ж-3307",
          "imageUrl":"https://collection.pushkinmuseum.art/api/spf/sample.jpg?w=800&h=800",
          "imageWidth":800,"imageHeight":574,"artistNative":"Monet Claude"}]
    """.trimIndent()

    @Test
    fun staedelItemMapsIdTitleArtistAndPrintUrl() {
        val item = StaedelIndex.fromJson(staedelSample).let { index ->
            // browse/search are suspend; the loader result is exposed through either.
            runBlocking { index.browse(1, seed = 1) }.first()
        }

        assertEquals("staedel-42", item.id)
        assertEquals("Villa by the Sea", item.title)
        assertEquals("Arnold Böcklin", item.artist)
        assertEquals("https://cdn.staedelmuseum.de/images/7a/74/1260/thumb-xl.jpg", item.imageUrl)
        assertEquals(item.imageUrl, item.printUrl)
        assertEquals("油画", item.category)
    }

    @Test
    fun pushkinItemMapsAndIgnoresArtistNative() {
        val item = PushkinIndex.fromJson(pushkinSample).let { index ->
            runBlocking { index.browse(1, seed = 1) }.first()
        }

        assertEquals("pushkin-78221", item.id)
        assertEquals("Luncheon on the grass", item.title)
        assertEquals("Claude Monet", item.artist)
        assertEquals("https://collection.pushkinmuseum.art/api/spf/sample.jpg?w=800&h=800", item.imageUrl)
        assertEquals(item.imageUrl, item.printUrl)
        assertEquals("油画", item.category)
    }

    @Test
    fun emptyIndexesAreSilent() = runBlocking {
        assertTrue(StaedelIndex.empty().browse(24).isEmpty())
        assertTrue(StaedelIndex.empty().search("monet", 40).isEmpty())
        assertTrue(PushkinIndex.empty().browse(24).isEmpty())
        assertTrue(PushkinIndex.empty().search("monet", 40).isEmpty())
    }

    @Test
    fun staedelBrowseRoutesThroughTheRepository() = runBlocking {
        val index = StaedelIndex.fromJson(
            File("src/main/assets/staedel_paintings.json").readText()
        )
        val dao = FakeExploreDao()
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = dao,
            staedelIndex = index
        )

        val result = repo.browse(ExploreRepository.SOURCE_STAEDEL, 24)

        assertTrue("staedel browse must not be empty", result.items.isNotEmpty())
        assertTrue(result.items.all { it.id.startsWith("${ExploreRepository.SOURCE_STAEDEL}-") })
        assertTrue("browse cards must be persisted so detail can resolve by id",
            dao.store.containsKey(result.items.first().id))
    }

    @Test
    fun pushkinSearchRoutesThroughTheRepositoryAndHitsMonet() = runBlocking {
        val index = PushkinIndex.fromJson(
            File("src/main/assets/pushkin_paintings.json").readText()
        )
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = FakeExploreDao(),
            pushkinIndex = index
        )

        val result = repo.search(ExploreRepository.SOURCE_PUSHKIN, "Monet")

        assertTrue("pushkin search for Monet must hit", result.items.isNotEmpty())
        assertTrue(result.items.all { it.id.startsWith("${ExploreRepository.SOURCE_PUSHKIN}-") })
        assertTrue(result.items.any { it.artist.contains("Monet", ignoreCase = true) })
    }

    @Test
    fun bothHallsJoinTheGlobalSearchRegistry() {
        assertTrue(ExploreRepository.SEARCH_ALL_SOURCES.contains(ExploreRepository.SOURCE_STAEDEL))
        assertTrue(ExploreRepository.SEARCH_ALL_SOURCES.contains(ExploreRepository.SOURCE_PUSHKIN))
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
            ExploreRepository.SEARCH_ALL_SOURCES.dropWhile { it != ExploreRepository.SOURCE_STAEDEL }
        )
    }
}
