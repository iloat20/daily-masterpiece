package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.net.ClevelandApi
import com.dailymasterpiece.app.data.net.ClevelandArtwork
import com.dailymasterpiece.app.data.net.ClevelandCreator
import com.dailymasterpiece.app.data.net.ClevelandImage
import com.dailymasterpiece.app.data.net.ClevelandImages
import com.dailymasterpiece.app.data.net.ClevelandInfo
import com.dailymasterpiece.app.data.net.ClevelandResponse
import com.dailymasterpiece.app.data.net.VaRecord
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.explore.ExploreViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Two regressions from the search review:
 *  - switching wings while a search is showing must replace the hall's browse
 *    pool, otherwise clearing the query reveals the previous museum's works;
 *  - clearing a query in the middle of a slow search must stop the spinner
 *    (the old shared loading flag was only reset when the query still matched).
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
            mapOf("Painting" to listOf(artwork(1)), "Print" to emptyList(), "Drawing" to emptyList())
        )
        val va = FakeVaApi(
            listOf(VaRecord(systemNumber = "O1", title = "Portrait", imageId = "X1", objectType = "Painting"))
        )
        val vm = ExploreViewModel(ExploreRepository(cleveland, FakeExploreDao(), vaApi = va))

        withTimeout(5_000) { vm.state.first { it.loaded && !it.loading && it.items.isNotEmpty() } }
        assertEquals(setOf("1"), vm.state.value.items.map { it.id }.toSet())

        vm.setQuery("monet")
        withTimeout(5_000) { vm.state.first { it.query == "monet" && !it.loading } }
        assertTrue("Cleveland has no Monet in this fake", vm.state.value.items.isEmpty())

        vm.setSource("va")
        withTimeout(5_000) {
            vm.state.first { it.source == "va" && it.query == "monet" && !it.loading && it.items.isNotEmpty() }
        }
        assertEquals(setOf("va-O1"), vm.state.value.items.map { it.id }.toSet())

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
