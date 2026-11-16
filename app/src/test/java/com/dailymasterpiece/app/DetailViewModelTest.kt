package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.ArtworkRepository
import com.dailymasterpiece.app.data.repo.PoemSource
import com.dailymasterpiece.app.data.repo.Quality
import com.dailymasterpiece.app.ui.detail.DetailViewModel
import com.dailymasterpiece.app.ui.detail.ShareCardMaker
import com.dailymasterpiece.app.ui.theme.Nocturne
import com.dailymasterpiece.app.ui.theme.ThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DetailViewModelTest {
    @Before fun setUp() { Dispatchers.setMain(Dispatchers.Unconfined) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun painting(id: Int) =
        Painting(id, "t$id", "en", "a", "ae", "y", "m", "s", "mus", "d", "acc", "油画", "desc", "url", 1, 1, 1)

    private class StubPoems(private val poem: Poem?) : PoemSource {
        override suspend fun byIndex(i: Int): Poem? = poem
    }

    private class StubShare : ShareCardMaker {
        var calls = 0
        override suspend fun compose(painting: Painting, poem: Poem?, palette: ThemeColors): File {
            calls++
            return File("card-${painting.id}.jpg")
        }
    }

    private fun viewModel(
        poem: Poem? = null,
        share: StubShare = StubShare(),
        vararg paintings: Painting
    ): Triple<DetailViewModel, StubShare, StubPoems> {
        val source = FakePaintings(paintings.toList())
        val poems = StubPoems(poem)
        val vm = DetailViewModel(
            source, poems, share,
            ArtworkRepository(source, FakeSettings(Quality.ORIGINAL), FakeDownloader())
        )
        return Triple(vm, share, poems)
    }

    @Test
    fun loadPublishesThePainting() = runBlocking {
        val vm = viewModel(poem = null, paintings = arrayOf(painting(7))).first
        vm.load(7)
        val state = withTimeout(10_000) { vm.state.first { it.painting != null } }
        assertEquals(7, state.painting!!.id)
    }

    @Test
    fun loadMissingPaintingKeepsTheEmptyState() = runBlocking {
        val vm = viewModel(poem = null, paintings = arrayOf(painting(7))).first
        vm.load(99)
        assertNull(vm.state.value.painting)
    }

    @Test
    fun missingVerseStillOpensThePage() = runBlocking {
        // A page with no paired verse must not fail; the card simply has no verse.
        val vm = viewModel(poem = null, paintings = arrayOf(painting(7))).first
        vm.load(7)
        val state = withTimeout(10_000) { vm.state.first { it.painting != null } }
        assertNull(state.poem)
    }

    @Test
    fun shareDrawsOneCardAndClearsItOnceHandedOff() = runBlocking {
        val poem = Poem(3, "竹杖芒鞋轻胜马", "宋", "苏轼", "定风波", "赏", 3)
        val (vm, share, _) = viewModel(poem = poem, paintings = arrayOf(painting(3)))
        vm.load(3)
        withTimeout(10_000) { vm.state.first { it.painting != null } }
        vm.share(Nocturne)
        val state = withTimeout(10_000) { vm.state.first { it.shareCard != null } }
        assertNotNull(state.shareCard)
        assertEquals(1, share.calls)
        vm.onShareLaunched()
        assertNull(vm.state.value.shareCard)
    }
}
