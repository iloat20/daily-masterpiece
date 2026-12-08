package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.FavoritesRepository
import com.dailymasterpiece.app.ui.timeline.TimelineViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TimelineViewModelTest {
    // viewModelScope needs a Main dispatcher; the state flow's build() runs on
    // Dispatchers.Default, so this waits on real time rather than virtual time.
    @Before fun setUp() { Dispatchers.setMain(Dispatchers.Unconfined) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun painting(i: Int) =
        Painting(i, "t$i", "en", "a", "ae", "y", "m", "s", "mus", "d", "acc", "油画", "desc", "url", 1, 1, 1)

    private fun repository(): DailyRepository = DailyRepository(
        FakePaintings((0 until 60).map { painting(it) }),
        FakePoems((0 until 60).map { Poem(it, "line", "唐", "李白", "t", "note", it) }),
        FakeHistory(),
        CompletableDeferred<Unit>().apply { complete(Unit) },
        clock = Clock.fixed(Instant.parse("2026-11-12T18:00:00Z"), ZoneId.of("Asia/Shanghai")),
        computeDispatcher = Dispatchers.Unconfined
    )

    @Test
    fun timelineCoversTheThirtyDaysEndingToday() = runBlocking {
        val repo = repository()
        val state = withTimeout(10_000) {
            TimelineViewModel(repo, FavoritesRepository(FakePaintings(emptyList()), FakeFavoriteDao()))
                .state.first { !it.loading }
        }

        val today = repo.todayEpochDay()
        assertEquals((0..29).map { today - it }, state.days.map { it.epochDay })
    }

    @Test
    fun refreshReloadsReadMarksFromHistory() = runBlocking {
        val history = FakeHistory()
        val repo = DailyRepository(
            FakePaintings((0 until 60).map { painting(it) }),
            FakePoems((0 until 60).map { Poem(it, "line", "唐", "李白", "t", "note", it) }),
            history,
            CompletableDeferred<Unit>().apply { complete(Unit) },
            clock = Clock.fixed(Instant.parse("2026-11-12T18:00:00Z"), ZoneId.of("Asia/Shanghai")),
            computeDispatcher = Dispatchers.Unconfined
        )
        val vm = TimelineViewModel(repo, FavoritesRepository(FakePaintings(emptyList()), FakeFavoriteDao()))
        val first = withTimeout(10_000) { vm.state.first { !it.loading && it.days.isNotEmpty() } }
        val day = first.days[1]
        repo.markViewed(day.epochDay, day.paintingId)

        vm.refresh()
        val refreshed = withTimeout(10_000) { vm.state.first { it.read.contains(day.epochDay) } }

        assertEquals(setOf(day.epochDay), refreshed.read)
    }
}
