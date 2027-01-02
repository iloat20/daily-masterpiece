package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.ExploreCache
import com.dailymasterpiece.app.data.db.ExploreDao
import com.dailymasterpiece.app.data.net.ClevelandApi
import com.dailymasterpiece.app.data.net.ClevelandArtwork
import com.dailymasterpiece.app.data.net.ClevelandCreator
import com.dailymasterpiece.app.data.net.ClevelandImage
import com.dailymasterpiece.app.data.net.ClevelandImages
import com.dailymasterpiece.app.data.net.ClevelandInfo
import com.dailymasterpiece.app.data.net.ClevelandResponse
import com.dailymasterpiece.app.data.net.VaRecord
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.NationalmuseumIndex
import com.dailymasterpiece.app.ui.common.Wings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FakeClevelandApi(
    private val byType: Map<String, List<ClevelandArtwork>>,
    private val totals: Map<String, Int> = emptyMap(),
    var searchResults: Map<String, List<ClevelandArtwork>> = emptyMap()
) : ClevelandApi {
    val queriedTypes = mutableListOf<String?>()
    val queries = mutableListOf<String?>()
    val skips = mutableListOf<Int>()
    var failTypes: Set<String> = emptySet()
    var cancelTypes: Set<String> = emptySet()
    var failAll: Boolean = false
    override suspend fun list(
        hasImage: Int, limit: Int, skip: Int, type: String?, q: String?
    ): ClevelandResponse {
        queriedTypes.add(type)
        queries.add(q)
        skips.add(skip)
        if (failAll) throw RuntimeException("offline")
        if (type in cancelTypes) throw CancellationException("cancelled")
        if (type in failTypes) throw RuntimeException("network down")
        if (!q.isNullOrBlank()) {
            // The repository normalises the cache key but forwards the raw
            // query, so match case-insensitively here.
            return ClevelandResponse(searchResults[q.lowercase()] ?: emptyList(), ClevelandInfo(0))
        }
        val all = byType[type] ?: emptyList()
        return ClevelandResponse(all, ClevelandInfo(totals[type] ?: all.size))
    }
}

class FakeExploreDao : ExploreDao {
    val store = mutableMapOf<String, ExploreCache>()
    override suspend fun insertAll(items: List<ExploreCache>) { items.forEach { store[it.sourceId] = it } }
    override suspend fun insertIfAbsent(items: List<ExploreCache>) {
        items.forEach { if (!store.containsKey(it.sourceId)) store[it.sourceId] = it }
    }
    // 内存镜像：真实事务边界由 Room 在 DAO 实现里包裹，纯 JUnit 不验证原子性。
    override suspend fun replaceBySource(key: String, rows: List<ExploreCache>) {
        deleteBySource(key)
        insertAll(rows)
    }
    override suspend fun recent(limit: Int) = store.values.sortedByDescending { it.fetchedAt }.take(limit)
    override suspend fun bySource(key: String, bareKey: String, limit: Int) =
        store.values.filter { it.source == key || it.source == bareKey }
            .sortedByDescending { it.fetchedAt }.take(limit)
    override suspend fun deleteBySource(key: String) {
        store.entries.removeAll { it.value.source == key }
    }
    override suspend fun deleteLegacySourceKeys() {
        store.entries.removeAll { !it.value.source.contains(":") }
    }
    override suspend fun pruneOlderThan(before: Long) {
        store.entries.removeAll { it.value.fetchedAt < before }
    }
    override suspend fun byId(id: String) = store[id]
}

class ExploreRepositoryTest {
    private fun artwork(
        id: Int,
        department: String,
        web: String? = "https://cdn/$id-w.jpg",
        type: String = ""
    ) = ClevelandArtwork(
        id = id,
        title = "Work $id",
        department = department,
        type = type,
        creators = listOf(ClevelandCreator("Artist")),
        images = if (web == null) null else ClevelandImages(
            web = ClevelandImage(web), print = ClevelandImage("https://cdn/$id-p.jpg")
        )
    )

    @Test
    fun refreshQueriesPictorialTypesAndMerges() = runBlocking {
        val api = FakeClevelandApi(
            mapOf(
                "Painting" to listOf(artwork(1, "European Painting and Sculpture")),
                "Print" to listOf(artwork(2, "Prints")),
                "Drawing" to listOf(artwork(3, "Drawings"))
            )
        )
        val dao = FakeExploreDao()
        val items = ExploreRepository(api, dao).refresh()
        assertTrue(api.queriedTypes.containsAll(listOf("Painting", "Print", "Drawing")))
        assertEquals(3, items.size)
        assertEquals(setOf("油画", "版画"), items.map { it.category }.toSet())
        assertTrue(dao.store.isNotEmpty())
    }

    @Test
    fun refreshDedupesByIdAcrossTypes() = runBlocking {
        val shared = artwork(7, "European Painting and Sculpture")
        val api = FakeClevelandApi(
            mapOf("Painting" to listOf(shared), "Print" to listOf(shared), "Drawing" to listOf(shared))
        )
        val items = ExploreRepository(api, FakeExploreDao()).refresh()
        assertEquals(1, items.size)
    }

    @Test
    fun refreshExcludesItemsWithoutWebImage() = runBlocking {
        val api = FakeClevelandApi(
            mapOf("Painting" to listOf(artwork(1, "European Painting and Sculpture", web = null), artwork(2, "Prints")))
        )
        val items = ExploreRepository(api, FakeExploreDao()).refresh()
        assertEquals(1, items.size)
        assertEquals("2", items.first().id)
    }

    @Test
    fun refreshFallsBackToCacheOnError() = runBlocking {
        val dao = FakeExploreDao()
        dao.insertAll(listOf(ExploreCache("old", "cleveland:", "Cached", "A", "https://x", "https://x", "油画", 1L)))
        val api = object : ClevelandApi {
            override suspend fun list(
                hasImage: Int, limit: Int, skip: Int, type: String?, q: String?
            ): ClevelandResponse = throw RuntimeException("network down")
        }
        val items = ExploreRepository(api, dao).refresh()
        assertEquals(1, items.size)
        assertEquals("Cached", items.first().title)
    }

    @Test
    fun refreshKeepsSuccessfulTypesWhenOneTypeFails() = runBlocking {
        val api = FakeClevelandApi(
            mapOf(
                "Painting" to listOf(artwork(1, "European Painting and Sculpture")),
                "Print" to listOf(artwork(2, "Prints")),
                "Drawing" to listOf(artwork(3, "Drawings"))
            )
        )
        api.failTypes = setOf("Print")
        val items = ExploreRepository(api, FakeExploreDao()).refresh()
        assertEquals(setOf("1", "3"), items.map { it.id }.toSet())
    }

    @Test
    fun refreshRethrowsCancellation() {
        val api = FakeClevelandApi(mapOf("Painting" to listOf(artwork(1, "Prints"))))
        api.cancelTypes = setOf("Painting")
        assertThrows(CancellationException::class.java) {
            runBlocking { ExploreRepository(api, FakeExploreDao()).refresh() }
        }
    }

    @Test
    fun refreshBoundsSkipByApiTotal() = runBlocking {
        val api = FakeClevelandApi(
            mapOf(
                "Painting" to listOf(artwork(1, "Painting", type = "Painting")),
                "Print" to listOf(artwork(2, "Prints", type = "Print")),
                "Drawing" to listOf(artwork(3, "Drawings", type = "Drawing"))
            ),
            totals = mapOf("Painting" to 30, "Print" to 30, "Drawing" to 30)
        )
        val items = ExploreRepository(api, FakeExploreDao()).refresh()
        assertEquals(3, items.size)
        // total(30) - PAGE_SIZE(12) = 18; the old hardcoded 0..8000 violated this.
        assertTrue("skip must stay inside the type's total: ${api.skips}", api.skips.all { it <= 18 })
    }

    @Test
    fun classifyUsesTypeAndOnlyChineseDepartmentIsChinesePainting() = runBlocking {
        val api = FakeClevelandApi(
            mapOf(
                "Painting" to listOf(
                    artwork(1, "Japanese Painting", type = "Print"),
                    artwork(2, "Chinese Art", type = "Painting")
                )
            )
        )
        val items = ExploreRepository(api, FakeExploreDao()).refresh()
        assertEquals("版画", items.first { it.id == "1" }.category)
        assertEquals("中国画", items.first { it.id == "2" }.category)
    }

    @Test
    fun sourceKeyEncodesQuery() {
        val repo = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao())
        assertEquals("cleveland:", repo.sourceKey(ExploreRepository.SOURCE_CLEVELAND))
        assertEquals("cleveland:monet", repo.sourceKey(ExploreRepository.SOURCE_CLEVELAND, "  Monet "))
        assertEquals("met:van gogh", repo.sourceKey(ExploreRepository.SOURCE_MET, "Van Gogh"))
        assertEquals("all:claude monet", repo.searchAllKey(" Claude Monet "))
    }

    @Test
    fun nationalmuseumBrowseWritesRowsSoDetailCanResolveById() = runBlocking {
        val index = NationalmuseumIndex.fromJson(
            File("src/main/assets/nationalmuseum_paintings.json").readText()
        )
        val dao = FakeExploreDao()
        val repo = ExploreRepository(
            api = FakeClevelandApi(emptyMap()),
            dao = dao,
            nationalmuseumIndex = index
        )

        val first = repo.browse(ExploreRepository.SOURCE_NATIONALMUSEUM, 24).items.first()

        assertTrue("browse card ${first.id} must be persisted", dao.store.containsKey(first.id))
        assertEquals(first.id, repo.byId(first.id)?.id)
    }

    @Test
    fun localSearchResultOpensWithoutBeingCachedFirst() = runBlocking {
        val collections = com.dailymasterpiece.app.data.repo.CollectionIndex.fromJson(
            File("src/main/assets/collections.json").readText()
        )
        val dao = FakeExploreDao()
        val repo = ExploreRepository(FakeClevelandApi(emptyMap()), dao, collections = collections)
        val item = repo.localSearch("Moonlight", 24).first { it.id == "ngaidx-214332" }

        assertFalse("local hits must not write per-keystroke cache rows", dao.store.containsKey(item.id))
        assertEquals(item.id, repo.byId(item.id)?.id)
    }

    @Test
    fun searchAllQueriesEveryMuseumNotJustOneWing() = runBlocking {
        val cleveland = FakeClevelandApi(
            emptyMap(),
            searchResults = mapOf("monet" to listOf(artwork(11, "European Painting", type = "Painting")))
        )
        val va = FakeVaApi(
            listOf(VaRecord(systemNumber = "O1", title = "Portrait", imageId = "X1", objectType = "Painting"))
        )
        val repo = ExploreRepository(cleveland, FakeExploreDao(), vaApi = va)

        val final = repo.searchAll("Monet").last()

        assertTrue("Cleveland must be queried", cleveland.queries.contains("Monet"))
        assertTrue("V&A must be queried even though it is not the selected wing", va.queries.contains("Monet"))
        assertEquals(setOf("11", "va-O1"), final.items.map { it.id }.toSet())
        assertFalse(final.degraded)
        assertEquals(
            "the search fan-out must cover the switcher plus the search-only WGA halls",
            Wings.all.map { it.key } + ExploreRepository.SEARCH_ONLY_SOURCES,
            ExploreRepository.SEARCH_ALL_SOURCES
        )
    }

    @Test
    fun searchAllOfflineWithNoCacheIsEmptyButDegraded() = runBlocking {
        val cleveland = FakeClevelandApi(emptyMap())
        cleveland.failAll = true
        val final = ExploreRepository(cleveland, FakeExploreDao()).searchAll("monet").last()
        // The local indexes still return clean empty lists; the network hall's
        // failure must not make this look like an honest "no match".
        assertTrue(final.items.isEmpty())
        assertTrue("offline global search must say it is degraded", final.degraded)
    }

    @Test
    fun searchPassesQueryAndCachesUnderQueryKey() = runBlocking {
        val api = FakeClevelandApi(
            emptyMap(),
            searchResults = mapOf("monet" to listOf(artwork(11, "European Painting", type = "Painting")))
        )
        val dao = FakeExploreDao()
        val repo = ExploreRepository(api, dao)
        val res = repo.search(ExploreRepository.SOURCE_CLEVELAND, "Monet")
        assertEquals(1, res.items.size)
        assertFalse(res.degraded)
        assertTrue(api.queries.contains("Monet"))
        assertEquals("cleveland:monet", dao.store["11"]?.source)
        // Second search must hit the Room cache even with the network off.
        api.failAll = true
        val again = repo.search(ExploreRepository.SOURCE_CLEVELAND, "monet")
        assertEquals(1, again.items.size)
        assertTrue("offline search should be flagged as degraded", again.degraded)
    }

    @Test
    fun searchCleanMissIsEmptyAndNotDegraded() = runBlocking {
        val dao = FakeExploreDao()
        dao.insertAll(
            listOf(
                ExploreCache(
                    "b1", "cleveland:", "Browse", "A", "https://x", "https://x", "油画",
                    System.currentTimeMillis()
                )
            )
        )
        val api = FakeClevelandApi(emptyMap())
        val res = ExploreRepository(api, dao).search(ExploreRepository.SOURCE_CLEVELAND, "zzz")
        // A keyword that matched nothing must not be dressed up as the hall's
        // browse cache ("离线 · 24 件"); that was the reported search bug.
        assertTrue(res.items.isEmpty())
        assertFalse(res.degraded)
    }

    @Test
    fun searchDoesNotStealTheBrowseRowItReturns() = runBlocking {
        val dao = FakeExploreDao()
        dao.insertAll(
            listOf(
                ExploreCache(
                    "11", "cleveland:", "Browse", "A", "https://x", "https://x", "油画",
                    System.currentTimeMillis()
                )
            )
        )
        val api = FakeClevelandApi(
            emptyMap(),
            searchResults = mapOf("monet" to listOf(artwork(11, "European Painting", type = "Painting")))
        )
        ExploreRepository(api, dao).search(ExploreRepository.SOURCE_CLEVELAND, "monet")
        // ExploreCache is keyed by artwork id alone; a plain REPLACE here would
        // move the work from the hall's offline pool into this query's key.
        assertEquals("cleveland:", dao.store["11"]?.source)
    }

    @Test
    fun chineseArtistNameIsTranslatedBeforeTheApi() = runBlocking {
        val api = FakeClevelandApi(
            emptyMap(),
            searchResults = mapOf("claude monet" to listOf(artwork(11, "European Painting", type = "Painting")))
        )
        val res = ExploreRepository(api, FakeExploreDao())
            .search(ExploreRepository.SOURCE_CLEVELAND, "莫奈")
        assertEquals(1, res.items.size)
        assertEquals("Claude Monet", api.queries.last())
    }

    @Test
    fun unknownChineseQueryKeepsTheApiUntouched() = runBlocking {
        val api = FakeClevelandApi(emptyMap())
        val res = ExploreRepository(api, FakeExploreDao())
            .search(ExploreRepository.SOURCE_CLEVELAND, "山水")
        // Free-text fields would match a work whose description merely mentions
        // the word; a Chinese-only term with no alias is a clean miss instead.
        assertTrue(res.items.isEmpty())
        assertFalse(res.degraded)
        assertTrue(api.queries.isEmpty())
    }

    @Test
    fun aQueryRefreshKeepsTheOlderCachedResultsItWasMeantToKeep() = runBlocking {
        val dao = FakeExploreDao()
        dao.insertAll(
            listOf(
                ExploreCache(
                    sourceId = "cleveland-99",
                    source = "cleveland:monet",
                    title = "Cached Monet",
                    artist = "Claude Monet",
                    imageUrl = "https://cdn/99-w.jpg",
                    printUrl = "https://cdn/99-p.jpg",
                    category = "油画",
                    fetchedAt = System.currentTimeMillis()
                )
            )
        )
        val api = FakeClevelandApi(
            emptyMap(),
            searchResults = mapOf("monet" to listOf(artwork(11, "European Painting", type = "Painting")))
        )

        val result = ExploreRepository(api, dao).search(ExploreRepository.SOURCE_CLEVELAND, "monet")

        assertEquals(1, result.items.size)
        assertTrue(dao.store.containsKey("cleveland-99"))
        assertTrue(dao.store.containsKey("11"))
    }

    @Test
    fun searchOfflineWithNoCacheReturnsEmptyDegraded() = runBlocking {
        val api = FakeClevelandApi(emptyMap())
        api.failAll = true
        val res = ExploreRepository(api, FakeExploreDao()).search(ExploreRepository.SOURCE_CLEVELAND, "monet")
        assertTrue(res.items.isEmpty())
        assertTrue(res.degraded)
    }
}
