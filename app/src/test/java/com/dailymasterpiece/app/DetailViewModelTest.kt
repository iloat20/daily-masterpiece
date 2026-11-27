package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.FavoriteDao
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.download.CardSaver
import com.dailymasterpiece.app.data.repo.ArtworkRepository
import com.dailymasterpiece.app.data.repo.FavoritesRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException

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
            // A real file: saving reads it back as bytes.
            val file = File.createTempFile("card-${painting.id}", ".jpg")
            file.writeBytes(ByteArray(8) { it.toByte() })
            file.deleteOnExit()
            return file
        }
    }

    private class StubSaver(private val fail: Boolean = false) : CardSaver {
        var saved: String? = null
        override suspend fun saveJpeg(bytes: ByteArray, fileName: String): Result<Unit> {
            saved = fileName
            return if (fail) Result.failure(IOException("gallery full")) else Result.success(Unit)
        }
    }

    private fun viewModel(
        poem: Poem? = null,
        share: StubShare = StubShare(),
        saver: StubSaver = StubSaver(),
        favorites: FavoriteDao = FakeFavoriteDao(),
        vararg paintings: Painting
    ): Triple<DetailViewModel, StubShare, StubPoems> {
        val source = FakePaintings(paintings.toList())
        val poems = StubPoems(poem)
        val vm = DetailViewModel(
            source, poems, share, saver,
            ArtworkRepository(source, FakeSettings(Quality.ORIGINAL), FakeDownloader()),
            FavoritesRepository(source, favorites)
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

    @Test
    fun saveWritesTheSameSheetIntoTheGallery() = runBlocking {
        val poem = Poem(9, "山气日夕佳", "晋", "陶渊明", "饮酒", "赏", 9)
        val saver = StubSaver()
        val (vm, share, _) = viewModel(poem = poem, saver = saver, paintings = arrayOf(painting(9)))
        vm.load(9)
        withTimeout(10_000) { vm.state.first { it.painting != null } }
        vm.save(Nocturne)
        val state = withTimeout(10_000) { vm.state.first { it.cardSaved } }
        assertTrue(state.cardSaved)
        assertEquals(1, share.calls)
        // "每日一画-t9.jpg" — the prefix and the title stem, not the raw path.
        assertEquals("每日一画-t9.jpg", saver.saved)
    }

    @Test
    fun saveFailureIsReportedWithoutLosingThePage() = runBlocking {
        val saver = StubSaver(fail = true)
        val vm = viewModel(saver = saver, paintings = arrayOf(painting(11))).first
        vm.load(11)
        withTimeout(10_000) { vm.state.first { it.painting != null } }
        vm.save(Nocturne)
        val state = withTimeout(10_000) { vm.state.first { it.saveCardFailed } }
        assertFalse(state.cardSaved)
        assertNotNull(state.painting)
    }

    @Test
    fun heartTogglesOnTheWallAndTheNextVisitReadsItBack() = runBlocking {
        // Two screens over one dao: the second must read the row, not a flag.
        val dao = FakeFavoriteDao()
        val (vm, _, _) = viewModel(favorites = dao, paintings = arrayOf(painting(21)))
        vm.load(21)
        withTimeout(10_000) { vm.state.first { it.painting != null } }
        assertFalse(vm.state.value.saved)

        vm.toggleSaved()
        withTimeout(10_000) { vm.state.first { it.saved && !it.togglingSave } }
        assertTrue(vm.state.value.saved)

        val (again, _, _) = viewModel(favorites = dao, paintings = arrayOf(painting(21)))
        again.load(21)
        val state = withTimeout(10_000) { again.state.first { it.painting != null } }
        assertTrue(state.saved)

        again.toggleSaved()
        withTimeout(10_000) { again.state.first { !it.saved && !it.togglingSave } }
        assertFalse(again.state.value.saved)
        assertTrue(dao.stored.isEmpty())
    }
}
