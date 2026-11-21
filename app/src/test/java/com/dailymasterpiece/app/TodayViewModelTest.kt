package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.ui.today.TodayViewModel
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
import java.time.LocalDate
import java.time.ZoneId

/**
 * The Today page is a "today" page first and an archive viewer second: a day
 * picked in the timeline must survive a resume on the same day, but must not
 * survive midnight — that was the bug where the morning's first entry still
 * showed yesterday's painting.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    // viewModelScope needs a Main dispatcher; the state flow's build() runs on
    // Dispatchers.Default, so this waits on real time rather than virtual time.
    @Before fun setUp() { Dispatchers.setMain(Dispatchers.Unconfined) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private class MutableClock(
        private var day: LocalDate,
        private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    ) : Clock() {
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = MutableClock(day, zone)
        override fun instant(): Instant = day.atStartOfDay(zone).toInstant()
        fun set(date: LocalDate) { day = date }
    }

    private fun painting(i: Int) =
        Painting(i, "t$i", "en", "a", "ae", "y", "m", "s", "mus", "d", "acc", "油画", "desc", "url", 1, 1, 1)

    private fun repository(clock: Clock): DailyRepository = DailyRepository(
        FakePaintings((0 until 60).map { painting(it) }),
        FakePoems((0 until 60).map { Poem(it, "line", "唐", "李白", "t", "note", it) }),
        FakeHistory(),
        CompletableDeferred<Unit>().apply { complete(Unit) },
        clock = clock,
        computeDispatcher = Dispatchers.Unconfined
    )

    @Test
    fun archivedSelectionSurvivesAResumeOnTheSameDay() = runBlocking {
        val clock = MutableClock(LocalDate.of(2026, 11, 21))
        val repo = repository(clock)
        val vm = TodayViewModel(repo)
        val third = repo.todayEpochDay() - 3

        vm.jumpTo(third)
        val opened = withTimeout(10_000) { vm.state.first { it.epochDay == third && !it.loading } }
        assertEquals(repo.pickFor(third).painting.id, opened.painting?.id)

        vm.onResume()
        val resumed = withTimeout(10_000) { vm.state.first { it.epochDay == third && !it.loading } }
        assertEquals(third, resumed.epochDay)
    }

    @Test
    fun theFirstEntryOfANewDayIsTodayNotTheArchivedDay() = runBlocking {
        val clock = MutableClock(LocalDate.of(2026, 11, 21))
        val repo = repository(clock)
        val vm = TodayViewModel(repo)
        val today = repo.todayEpochDay()
        vm.jumpTo(today - 3)
        withTimeout(10_000) { vm.state.first { it.epochDay == today - 3 && !it.loading } }

        clock.set(LocalDate.of(2026, 11, 22))
        vm.onResume()
        val tomorrow = repo.todayEpochDay()
        val state = withTimeout(10_000) { vm.state.first { it.epochDay == tomorrow && !it.loading } }

        assertEquals(tomorrow, state.epochDay)
        assertEquals(repo.pickFor(tomorrow).painting.id, state.painting?.id)
    }
}
