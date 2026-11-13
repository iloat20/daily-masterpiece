package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.ExploreCache
import com.dailymasterpiece.app.data.db.ExploreDao
import com.dailymasterpiece.app.data.net.ClevelandApi
import com.dailymasterpiece.app.data.net.ClevelandArtwork
import com.dailymasterpiece.app.data.net.ClevelandCreator
import com.dailymasterpiece.app.data.net.ClevelandImage
import com.dailymasterpiece.app.data.net.ClevelandImages
import com.dailymasterpiece.app.data.net.ClevelandResponse
import com.dailymasterpiece.app.data.repo.ExploreRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeClevelandApi(private val resp: ClevelandResponse) : ClevelandApi {
    var lastDepartment: String? = null
    override suspend fun list(hasImage: Int, limit: Int, skip: Int, department: String?): ClevelandResponse {
        lastDepartment = department
        return resp
    }
}

class FakeExploreDao : ExploreDao {
    val store = mutableMapOf<String, ExploreCache>()
    override suspend fun insertAll(items: List<ExploreCache>) { items.forEach { store[it.sourceId] = it } }
    override suspend fun recent(limit: Int) = store.values.sortedByDescending { it.fetchedAt }.take(limit)
    override suspend fun byId(id: String) = store[id]
}

class ExploreRepositoryTest {
    private fun paintingArtwork(id: Int) = ClevelandArtwork(
        id = id,
        title = "Painting $id",
        department = "European Painting and Sculpture",
        creators = listOf(ClevelandCreator("Claude Monet")),
        images = ClevelandImages(web = ClevelandImage("https://cdn/$id-w.jpg"), print = ClevelandImage("https://cdn/$id-p.jpg"))
    )

    @Test
    fun refreshQueriesThePaintingsDepartment() = runBlocking {
        val api = FakeClevelandApi(ClevelandResponse(listOf(paintingArtwork(1), paintingArtwork(2))))
        val dao = FakeExploreDao()
        val repo = ExploreRepository(api, dao)
        val items = repo.refresh()
        assertEquals("European Painting and Sculpture", api.lastDepartment)
        assertEquals(2, items.size)
        assertEquals("油画", items.first().category)
        assertTrue(dao.store.isNotEmpty()) // cached to Room
    }

    @Test
    fun refreshFallsBackToCacheOnError() = runBlocking {
        val dao = FakeExploreDao()
        dao.insertAll(listOf(ExploreCache("old", "cleveland", "Cached", "A", "https://x", "https://x", "油画", 1L)))
        val api = object : ClevelandApi {
            override suspend fun list(hasImage: Int, limit: Int, skip: Int, department: String?): ClevelandResponse =
                throw RuntimeException("network down")
        }
        val items = ExploreRepository(api, dao).refresh()
        assertEquals(1, items.size)
        assertEquals("Cached", items.first().title)
    }
}
