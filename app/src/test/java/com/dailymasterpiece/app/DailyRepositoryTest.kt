package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.DailyHistory
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.HistorySource
import com.dailymasterpiece.app.data.repo.PaintingSource
import com.dailymasterpiece.app.data.repo.PoemSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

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

class DailyRepositoryTest {
    private fun painting(i: Int) =
        Painting(i, "t$i", "en", "a", "ae", "y", "m", "s", "mus", "d", "acc", "油画", "desc", "url", 1, 1, 1)
    private fun poem(i: Int) = Poem(i, "line", "唐", "李白", "t", "note", i)

    @Test
    fun pickPairsPaintingAndPoemByIndex() = runBlocking {
        val paintings = (0 until 60).map { painting(it) }
        val poems = (0 until 60).map { poem(it) }
        val repo = DailyRepository(FakePaintings(paintings), FakePoems(poems), FakeHistory())
        val pick = repo.pickFor(65)
        assertEquals(5, pick.painting.id)
        assertEquals(5, pick.poem.pairIndex)
        assertEquals(66, pick.issue)
    }

    @Test
    fun markViewedRecordsHistory() = runBlocking {
        val history = FakeHistory()
        val repo = DailyRepository(FakePaintings((0 until 60).map { painting(it) }), FakePoems((0 until 60).map { poem(it) }), history)
        repo.markViewed(1000L, 3)
        assertEquals(1, history.all().size)
        assertEquals(1000L, history.all().first().epochDay)
    }
}
