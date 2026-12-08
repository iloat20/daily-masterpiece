package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.DailyHistory
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.HistorySource
import com.dailymasterpiece.app.data.repo.PaintingSource
import com.dailymasterpiece.app.data.repo.PoemSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class FakePaintings(private val list: List<Painting>) : PaintingSource {
    override suspend fun all() = list
    override suspend fun byId(id: Int) = list.find { it.id == id }
}

class FakePoems(private val list: List<Poem>) : PoemSource {
    override suspend fun byIndex(i: Int) = list.find { it.pairIndex == i }
}

class FakeHistory : HistorySource {
    val map = mutableMapOf<Long, DailyHistory>()
    override suspend fun upsert(h: DailyHistory) { map[h.epochDay] = h }
    override suspend fun all() = map.values.toList()
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DailyRepositoryTest {
    private fun painting(i: Int) =
        Painting(i, "t$i", "en", "a", "ae", "y", "m", "s", "mus", "d", "acc", "油画", "desc", "url", 1, 1, 1)
    private fun poem(i: Int) = Poem(i, "line", "唐", "李白", "t", "note", i)
    private fun ready() = CompletableDeferred<Unit>().apply { complete(Unit) }

    @Test
    fun pickPairsPaintingAndPoemByIndex() = runBlocking {
        val paintings = (0 until 60).map { painting(it) }
        val poems = (0 until 60).map { poem(it) }
        val repo = DailyRepository(FakePaintings(paintings), FakePoems(poems), FakeHistory(), ready())
        val pick = repo.pickFor(65)
        // Which painting a day lands on is decided by DailySchedule, but the
        // poem must always be the one paired with that painting.
        assertEquals(pick.painting.id, pick.poem.pairIndex)
        // Anchored at 2026-01-01: epoch 65 is 1970-03-07, the 66th day of its year,
        // so the label is 66 and a 60-row dataset wraps it to row 5.
        assertEquals(66, pick.issue)
        assertEquals(5, pick.painting.id)
        assertEquals(pick.painting, repo.pickFor(65).painting)
    }

    @Test
    fun markViewedRecordsHistory() = runBlocking {
        val history = FakeHistory()
        val repo = DailyRepository(FakePaintings((0 until 60).map { painting(it) }), FakePoems((0 until 60).map { poem(it) }), history, ready())
        repo.markViewed(1000L, 3)
        assertEquals(1, history.all().size)
        assertEquals(1000L, history.all().first().epochDay)
    }

    @Test
    fun hasDataWaitsUntilSeedReady() = runTest {
        val seedReady = CompletableDeferred<Unit>()
        val repo = DailyRepository(
            FakePaintings(listOf(painting(0))), FakePoems(listOf(poem(0))), FakeHistory(), seedReady,
            computeDispatcher = StandardTestDispatcher(testScheduler)
        )
        var result: Boolean? = null
        val job = launch { result = repo.hasData() }
        advanceUntilIdle()
        assertNull("hasData must suspend until seed import completes", result)
        seedReady.complete(Unit)
        advanceUntilIdle()
        assertEquals(true, result)
        job.cancel()
    }

    @Test
    fun todayEpochDayUsesLocalDate() {
        // 2026-11-12T18:00Z is already 2026-11-13 02:00 in Asia/Shanghai.
        // The old UTC implementation returned the previous day here.
        val clock = Clock.fixed(Instant.parse("2026-11-12T18:00:00Z"), ZoneId.of("Asia/Shanghai"))
        val repo = DailyRepository(FakePaintings(emptyList()), FakePoems(emptyList()), FakeHistory(), ready(), clock)
        assertEquals(LocalDate.of(2026, 11, 13).toEpochDay(), repo.todayEpochDay())
    }

    @Test
    fun pickForEmptyDatasetFailsClearly() {
        val repo = DailyRepository(FakePaintings(emptyList()), FakePoems(emptyList()), FakeHistory(), ready())
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repo.pickFor(65) }
        }
    }
}
