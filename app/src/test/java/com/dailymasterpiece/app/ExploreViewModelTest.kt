package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.net.ClevelandApi
import com.dailymasterpiece.app.data.net.ClevelandArtwork
import com.dailymasterpiece.app.data.net.ClevelandCreator
import com.dailymasterpiece.app.data.net.ClevelandImage
import com.dailymasterpiece.app.data.net.ClevelandImages
import com.dailymasterpiece.app.data.net.ClevelandInfo
import com.dailymasterpiece.app.data.net.ClevelandResponse
import com.dailymasterpiece.app.data.net.VaRecord
import com.dailymasterpiece.app.data.repo.CollectionIndex
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.RecentSearches
import com.dailymasterpiece.app.data.repo.SearchHistory
import com.dailymasterpiece.app.ui.explore.ExploreIntent
import com.dailymasterpiece.app.ui.explore.ExploreViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Search is global across every museum, while the wing chip still owns the
 * browse pool:
 *  - a query must not be limited to the selected wing;
 *  - switching wings while a search is showing must replace the hall's browse
 *    pool, otherwise clearing the query reveals the previous museum's works;
 *  - clearing a query in the middle of a slow search must stop the spinner.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ExploreViewModelTest {
    @Before fun setUp() { Dispatchers.setMain(Dispatchers.Unconfined) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun artwork(id: Int) = ClevelandArtwork(
        id = id,
        title = "Work $id",
        department = "European Painting",
        type = "Painting",
        creators = listOf(ClevelandCreator("Claude Monet")),
        images = ClevelandImages(
            web = ClevelandImage("https://cdn/$id-w.jpg"),
            print = ClevelandImage("https://cdn/$id-p.jpg")
        )
    )

    @Test
    fun switchingWingWhileSearchingReplacesTheBrowsePool() = runBlocking {
        val cleveland = FakeClevelandApi(
            mapOf("Painting" to listOf(artwork(1)), "Print" to emptyList(), "Drawing" to emptyList()),
            searchResults = mapOf("monet" to listOf(artwork(1)))
        )
        val va = FakeVaApi(
            listOf(VaRecord(systemNumber = "O1", title = "Portrait", imageId = "X1", objectType = "Painting"))
        )
        val vm = ExploreViewModel(ExploreRepository(cleveland, FakeExploreDao(), vaApi = va))

        withTimeout(5_000) { vm.state.first { it.loaded && !it.loading && it.items.isNotEmpty() } }
        assertEquals(setOf("1"), vm.state.value.items.map { it.id }.toSet())

        vm.setQuery("monet")
        withTimeout(5_000) { vm.state.first { it.query == "monet" && !it.loading } }
        // The selected wing is Cleveland, but the query must already reach V&A.
        assertEquals(setOf("1", "va-O1"), vm.state.value.items.map { it.id }.toSet())

        vm.setSource("va")
        withTimeout(5_000) {
            vm.state.first { it.source == "va" && it.query == "monet" && !it.loading && it.items.isNotEmpty() }
        }
        assertEquals(setOf("1", "va-O1"), vm.state.value.items.map { it.id }.toSet())

        vm.clearQuery()
        withTimeout(5_000) {
            vm.state.first { it.query == "" && !it.loading && it.items.isNotEmpty() }
        }
        // The bug showed Cleveland's "1" under the V&A chip here.
        assertEquals(setOf("va-O1"), vm.state.value.items.map { it.id }.toSet())
    }

    @Test
    fun clearingAQueryStopsAnInFlightSearch() = runBlocking<Unit> {
        val api = GatedClevelandApi()
        val vm = ExploreViewModel(ExploreRepository(api, FakeExploreDao()))
        withTimeout(5_000) { vm.state.first { it.loaded && !it.loading && it.items.isNotEmpty() } }

        vm.setQuery("slow")
        withTimeout(5_000) { api.started.await() }
        withTimeout(5_000) { vm.state.first { it.query == "slow" && it.loading && it.items.isEmpty() } }

        vm.clearQuery()
        withTimeout(5_000) { vm.state.first { it.query == "" && !it.loading && it.items.isNotEmpty() } }
        api.gate.complete(Unit)
    }

    @Test
    fun searchLoadingDoesNotLightThePullToRefreshIndicator() = runBlocking<Unit> {
        val api = GatedClevelandApi()
        val vm = ExploreViewModel(ExploreRepository(api, FakeExploreDao()))
        withTimeout(5_000) { vm.state.first { it.loaded && !it.loading && it.items.isNotEmpty() } }

        vm.setQuery("slow")
        withTimeout(5_000) { api.started.await() }
        val searching = withTimeout(5_000) {
            vm.state.first { it.query == "slow" && it.loading }
        }
        assertTrue("the search spinner itself must stay on", searching.searching)
        assertFalse("pull-to-refresh must not spin for a search", searching.browseLoading)

        vm.clearQuery()
        api.gate.complete(Unit)
    }

    @Test
    fun localIndexAnswersBeforeSlowNetwork() = runBlocking<Unit> {
        val api = GatedClevelandApi()
        val collection = CollectionIndex.fromJson(
            """
            [
              {
                "id": "c1",
                "title": "印象派",
                "note": "",
                "works": [
                  {
                    "id": "met-monet",
                    "title": "Water Lilies",
                    "artist": "Claude Monet",
                    "image": "https://example.com/monet.jpg",
                    "category": "油画",
                    "year": 1906
                  }
                ]
              }
            ]
            """.trimIndent()
        )
        val vm = ExploreViewModel(ExploreRepository(api, FakeExploreDao(), collections = collection))
        withTimeout(5_000) { vm.state.first { it.loaded && !it.loading && it.items.isNotEmpty() } }

        vm.setQuery("莫奈")
        val local = withTimeout(5_000) {
            vm.state.first { it.query == "莫奈" && it.items.any { item -> item.id == "met-monet" } }
        }
        assertEquals(setOf("met-monet"), local.items.map { it.id }.toSet())
        assertTrue("local results must not wait for the museum API", local.loading)
        api.gate.complete(Unit)
    }

    @Test
    fun submitAndClearDriveThePersistedRecentSearches() = runBlocking<Unit> {
        val history = FakeSearchHistory()
        val vm = ExploreViewModel(ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao()), history)
        vm.setQuery("莫奈")
        vm.onIntent(ExploreIntent.SubmitSearch)
        withTimeout(5_000) { vm.state.first { it.recentSearches.contains("莫奈") } }
        assertEquals(listOf("莫奈"), history.recorded)

        vm.onIntent(ExploreIntent.ClearRecentSearches)
        withTimeout(5_000) { vm.state.first { it.recentSearches.isEmpty() } }
    }

    @Test
    fun pickingARecentSearchBumpsItToTheFront() = runBlocking<Unit> {
        val history = FakeSearchHistory(listOf("venice", "monet"))
        val vm = ExploreViewModel(ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao()), history)
        withTimeout(5_000) { vm.state.first { it.recentSearches.isNotEmpty() } }

        vm.onIntent(ExploreIntent.RecentSearchPicked("monet"))
        val state = withTimeout(5_000) {
            vm.state.first { it.query == "monet" && it.recentSearches.firstOrNull() == "monet" }
        }
        assertEquals(listOf("monet", "venice"), state.recentSearches)
        assertEquals(listOf("monet"), history.recorded)
    }

    private class FakeSearchHistory(initial: List<String> = emptyList()) : SearchHistory {
        val recorded = mutableListOf<String>()
        private val recent = MutableStateFlow<List<String>>(initial)
        override val recentSearchesFlow = recent
        override suspend fun recordSearch(query: String) {
            recorded += query
            recent.value = RecentSearches.add(recent.value, query)
        }
        override suspend fun clearRecentSearches() { recent.value = emptyList() }
    }

    private class GatedClevelandApi : ClevelandApi {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        override suspend fun list(
            hasImage: Int, limit: Int, skip: Int, type: String?, q: String?
        ): ClevelandResponse {
            if (!q.isNullOrBlank()) {
                started.complete(Unit)
                gate.await()
            }
            val item = ClevelandArtwork(
                id = 1,
                title = "Work 1",
                department = "European Painting",
                type = "Painting",
                creators = listOf(ClevelandCreator("Artist")),
                images = ClevelandImages(
                    web = ClevelandImage("https://cdn/1-w.jpg"),
                    print = ClevelandImage("https://cdn/1-p.jpg")
                )
            )
            return ClevelandResponse(listOf(item), ClevelandInfo(1))
        }
    }
}
