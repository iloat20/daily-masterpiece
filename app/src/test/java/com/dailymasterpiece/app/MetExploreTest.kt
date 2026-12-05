package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.ExploreCache
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.net.MetApi
import com.dailymasterpiece.app.data.net.MetObject
import com.dailymasterpiece.app.data.net.MetSearchResponse
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.FamousIndex
import com.dailymasterpiece.app.data.repo.MetMirror
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FakeMetApi(
    private val ids: List<Int>,
    private val objects: Map<Int, MetObject>
) : MetApi {
    override suspend fun search(isHighlight: Boolean, hasImages: Boolean, q: String?): MetSearchResponse =
        MetSearchResponse(ids.size, ids)

    override suspend fun objectById(id: Int): MetObject =
        objects[id] ?: throw RuntimeException("missing object $id")
}

class MetExploreTest {
    private val metImage = "https://images.metmuseum.org/CRDImages/ep/web-large/DP-42549-001.jpg"
    private val commonsMirror = "https://upload.wikimedia.org/wikipedia/commons/c/ce/Wheat-Field.jpg"

    private fun metObject(id: Int, publicDomain: Boolean = true, image: String = metImage) = MetObject(
        objectID = id,
        title = "Wheat Field with Cypresses",
        artistDisplayName = "Vincent van Gogh",
        department = "European Paintings",
        isPublicDomain = publicDomain,
        primaryImageSmall = image
    )

    private fun repo(api: MetApi, mirror: MetMirror, dao: FakeExploreDao = FakeExploreDao()) =
        ExploreRepository(FakeClevelandApi(emptyMap()), dao, api, mirror) to dao

    @Test
    fun refreshMetServesTheApiImageAndFiltersNonPublicDomain() = runBlocking {
        val mirror = MetMirror(mapOf("436535" to commonsMirror))
        val api = FakeMetApi(
            ids = listOf(436535, 999),
            objects = mapOf(436535 to metObject(436535), 999 to metObject(999, publicDomain = false))
        )
        val (r, dao) = repo(api, mirror)
        val items = r.refreshMet()
        assertEquals(1, items.size)
        assertEquals("met-436535", items.first().id)
        assertEquals(CommonsImage.metApiImage(436535), items.first().imageUrl)
        assertEquals("油画", items.first().category)
        assertEquals(r.sourceKey(ExploreRepository.SOURCE_MET), dao.store["met-436535"]?.source)
    }

    @Test
    fun refreshMetUsesTheApiImageWithoutAMirrorEntry() = runBlocking {
        val api = FakeMetApi(listOf(123), mapOf(123 to metObject(123)))
        val (r, _) = repo(api, MetMirror.empty())
        val items = r.refreshMet()
        assertEquals(1, items.size)
        assertEquals(CommonsImage.metApiImage(123), items.first().imageUrl)
    }

    @Test
    fun refreshMetKeepsPublicDomainObjectsEvenWithoutAPrimaryImage() = runBlocking {
        // The API image endpoint is derived from the object id, so a blank
        // primaryImageSmall no longer means "no picture".
        val api = FakeMetApi(listOf(123), mapOf(123 to metObject(123, image = "")))
        val (r, _) = repo(api, MetMirror.empty())
        assertEquals(1, r.refreshMet().size)
    }

    @Test
    fun refreshMetFallsBackToItsOwnCacheOnError() = runBlocking {
        val dao = FakeExploreDao()
        dao.insertAll(
            listOf(
                ExploreCache("met-old", "met:", "Cached Met", "A", "https://x", "https://x", "油画", 1L)
            )
        )
        val api = object : MetApi {
            override suspend fun search(isHighlight: Boolean, hasImages: Boolean, q: String?): MetSearchResponse =
                throw RuntimeException("network down")
            override suspend fun objectById(id: Int): MetObject = throw RuntimeException("network down")
        }
        val (r, _) = repo(api, MetMirror.empty(), dao)
        val items = r.refreshMet()
        assertEquals(1, items.size)
        assertEquals("Cached Met", items.first().title)
    }

    @Test
    fun cachedFiltersBySource() = runBlocking {
        val dao = FakeExploreDao()
        dao.insertAll(
            listOf(
                ExploreCache("c1", "cleveland:", "Cleveland", "A", "https://x", "https://x", "油画", 1L),
                ExploreCache("m1", "met:", "Met", "B", "https://y", "https://y", "油画", 2L)
            )
        )
        val (r, _) = repo(FakeMetApi(emptyList(), emptyMap()), MetMirror.empty(), dao)
        assertEquals(listOf("m1"), r.cached(ExploreRepository.SOURCE_MET).map { it.id })
        assertEquals(listOf("c1"), r.cached(ExploreRepository.SOURCE_CLEVELAND).map { it.id })
        assertEquals(2, r.cached().size)
    }

    @Test
    fun mirrorSeedsHighlightSearchWithVerifiedIds() = runBlocking {
        val mirror = MetMirror(mapOf("436535" to commonsMirror))
        val api = FakeMetApi(emptyList(), mapOf(436535 to metObject(436535)))
        val (r, _) = repo(api, mirror)
        // knownIds() are queried even when the highlight search returns nothing.
        assertEquals(1, r.refreshMet().size)
        assertEquals(listOf(436535), mirror.knownIds())
    }

    @Test
    fun browseFillsTheMetSixWithLiveHighlights() = runBlocking {
        val api = FakeMetApi((1..24).toList(), (1..24).associateWith { metObject(it) })
        val famous = FamousIndex.fromJson(File("src/main/assets/famous_24.json").readText())
        val r = ExploreRepository(
            FakeClevelandApi(emptyMap()), FakeExploreDao(), api, MetMirror.empty(),
            famousIndex = famous
        )

        val result = r.browse(ExploreRepository.SOURCE_MET, 24)

        assertEquals(24, result.items.size)
        assertFalse(result.degraded)
        assertTrue("curated works must lead", result.items.take(6).all { it.id.startsWith("famous-met-") })
        assertTrue("live works must fill the rest", result.items.drop(6).all { it.id.startsWith("met-") })
    }
}
