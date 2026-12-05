package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.ExploreCache
import com.dailymasterpiece.app.data.repo.Downloader
import com.dailymasterpiece.app.data.repo.ExploreItem
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.explore.ExploreDetailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ExploreDetailViewModelTest {
    @Before fun setUp() { Dispatchers.setMain(Dispatchers.Unconfined) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private val item = ExploreItem(
        id = "cleveland-42",
        title = "A Painting",
        artist = "An Artist",
        imageUrl = "https://cdn/42-w.jpg",
        printUrl = "https://cdn/42-p.jpg",
        category = "油画"
    )

    private fun repoWith(entry: ExploreItem?): ExploreRepository {
        val dao = FakeExploreDao()
        if (entry != null) {
            dao.store[entry.id] = ExploreCache(
                sourceId = entry.id,
                source = "cleveland",
                title = entry.title,
                artist = entry.artist,
                imageUrl = entry.imageUrl,
                printUrl = entry.printUrl,
                category = entry.category,
                fetchedAt = 1L
            )
        }
        return ExploreRepository(FakeClevelandApi(emptyMap()), dao)
    }

    private class StubDownloader(private val fail: Boolean) : Downloader {
        override suspend fun save(url: String, fileName: String, onProgress: (Float) -> Unit): Result<Unit> {
            onProgress(0.4f)
            return if (fail) Result.failure(java.io.IOException("offline")) else Result.success(Unit)
        }
    }

    @Test
    fun aCachedWorkPublishesItemAndFinishesLoading() = runBlocking {
        val vm = ExploreDetailViewModel(repoWith(item), StubDownloader(fail = false))
        vm.load(item.id)
        val state = withTimeout(5_000) { vm.state.first { it.loaded } }
        assertEquals(item, state.item)
        assertNull(state.error)
        assertFalse(state.downloadFailed)
    }

    @Test
    fun aMissingWorkDoesNotClaimLoadingForever() = runBlocking {
        val vm = ExploreDetailViewModel(repoWith(null), StubDownloader(fail = false))
        vm.load("cleveland-gone")
        val state = withTimeout(5_000) { vm.state.first { it.loaded } }
        assertTrue(state.loaded)
        assertNull(state.item)
        assertNull(state.error)
    }

    @Test
    fun aFailedDownloadIsReportedInsteadOfSilentlyResetting() = runBlocking {
        val vm = ExploreDetailViewModel(repoWith(item), StubDownloader(fail = true))
        vm.load(item.id)
        withTimeout(5_000) { vm.state.first { it.loaded } }
        vm.download()
        val state = withTimeout(5_000) { vm.state.first { it.downloadFailed } }
        assertNull(state.progress)
        assertFalse(state.done)
        assertNotNull(state.item)
    }
}
