package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.PinakothekIndex
import com.dailymasterpiece.app.data.repo.WhitneyIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Two bundled indexes built from museum collection APIs that the build
 * network reaches without a key: the Whitney (2,626 paintings, museum
 * copyright) and the Bavarian State Painting Collections (11,706 paintings
 * with CC BY-SA 3.0 images). Every record was image-verified by its build
 * script; this pins the shape the repository and the detail screen rely on.
 */
class WhitneyPinakothekIndexTest {

    private fun load(asset: String) = File("src/main/assets/$asset").readText()

    @Test
    fun whitneyAssetKeepsVerifiedHttpsImagesOnTheMuseumMediaHost() {
        val index = WhitneyIndex.fromJson(load("whitney_paintings.json"))
        val items = runBlocking { index.browse(Int.MAX_VALUE) }
        assertTrue("whitney index is empty", items.size >= 500)
        assertTrue(items.all { it.id.startsWith("${ExploreRepository.SOURCE_WHITNEY}-") })
        assertTrue(items.all { it.imageUrl.startsWith("https://whitneymedia.org/") })
        assertEquals(items.size, items.map { it.id }.distinct().size)
        assertEquals(items.size, items.map { it.imageUrl }.distinct().size)
        assertTrue(items.all { it.title.isNotBlank() && it.artist.isNotBlank() })
        assertTrue(items.all { it.category == "油画" })
    }

    @Test
    fun pinakothekAssetKeepsCcLicensedFullSizeImages() {
        val index = PinakothekIndex.fromJson(load("pinakothek_paintings.json"))
        val items = runBlocking { index.browse(Int.MAX_VALUE) }
        assertTrue("pinakothek index is empty", items.size >= 500)
        assertTrue(items.all { it.id.startsWith("${ExploreRepository.SOURCE_PINAKOTHEK}-") })
        assertTrue(items.all { it.imageUrl.startsWith("https://cdn.thenetexperts.info/") })
        // Every file name carries the museum's CC tag; nothing unlicensed slips in.
        assertTrue(items.all { it.imageUrl.contains("_CC-BY-SA_") || it.imageUrl.contains("_CC0_") })
        assertEquals(items.size, items.map { it.id }.distinct().size)
        assertEquals(items.size, items.map { it.imageUrl }.distinct().size)
        assertTrue(items.all { it.title.isNotBlank() && it.artist.isNotBlank() })
    }

    @Test
    fun whitneyBrowseAndSearchResolveThroughTheRepository() = runBlocking {
        val dao = FakeExploreDao()
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = dao,
            whitneyIndex = WhitneyIndex.fromJson(load("whitney_paintings.json"))
        )
        val browse = repo.browse(ExploreRepository.SOURCE_WHITNEY, 24)
        assertTrue("whitney browse must not be empty", browse.items.isNotEmpty())
        assertTrue(browse.items.all { it.id.startsWith("${ExploreRepository.SOURCE_WHITNEY}-") })
        assertTrue("browse cards must be persisted so detail can resolve by id",
            dao.store.containsKey(browse.items.first().id))
        val artist = browse.items.first().artist
        val hit = repo.search(ExploreRepository.SOURCE_WHITNEY, artist)
        assertTrue("whitney search for $artist must hit", hit.items.isNotEmpty())
        assertTrue(hit.items.all { it.id.startsWith("${ExploreRepository.SOURCE_WHITNEY}-") })
    }

    @Test
    fun pinakothekBrowseAndSearchResolveThroughTheRepository() = runBlocking {
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = FakeExploreDao(),
            pinakothekIndex = PinakothekIndex.fromJson(load("pinakothek_paintings.json"))
        )
        val browse = repo.browse(ExploreRepository.SOURCE_PINAKOTHEK, 24)
        assertTrue("pinakothek browse must not be empty", browse.items.isNotEmpty())
        assertTrue(browse.items.all { it.id.startsWith("${ExploreRepository.SOURCE_PINAKOTHEK}-") })
        val artist = browse.items.first().artist
        val hit = repo.search(ExploreRepository.SOURCE_PINAKOTHEK, artist)
        assertTrue("pinakothek search for $artist must hit", hit.items.isNotEmpty())
        assertTrue(hit.items.all { it.id.startsWith("${ExploreRepository.SOURCE_PINAKOTHEK}-") })
    }

    @Test
    fun bothHallsJoinTheGlobalSearchRegistryAtTheTail() {
        val sources = ExploreRepository.SEARCH_ALL_SOURCES
        assertEquals(
            listOf(
                ExploreRepository.SOURCE_PUSHKIN,
                ExploreRepository.SOURCE_WHITNEY,
                ExploreRepository.SOURCE_PINAKOTHEK,
                ExploreRepository.SOURCE_CAPODIMONTE
            ),
            sources.filterNot { it in ExploreRepository.SEARCH_ONLY_SOURCES }.takeLast(4)
        )
    }
}
