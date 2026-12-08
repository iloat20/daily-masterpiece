package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.DailyHistory
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.HistorySource
import com.dailymasterpiece.app.data.repo.PaintingSource
import com.dailymasterpiece.app.data.repo.PoemSource
import com.dailymasterpiece.app.domain.EditionIds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * 12 月 31 日与 1 月 1 日只差一天，却必须来自两册不同的画。缺一册时
 * 退回最近可用的一册，不能让跨年那一刻空着。
 */
class EditionPicksTest {
    private fun painting(year: Int, slot: Int) = Painting(
        id = EditionIds.id(year, slot),
        title = "t$slot", titleEn = "T$slot", artist = "a", artistEn = "A", year = "1900",
        medium = "oil", size = "1x1", museum = "m", department = "d", accession = "x",
        category = "c", description = "desc", commonsUrl = unitUrl(slot),
        imageWidth = 100, imageHeight = 100, imageBytes = 1
    )

    private fun unitUrl(slot: Int) = "https://example.com/$slot.jpg"

    private fun poem(id: Int) = Poem(id, "line$id", "唐", "王维", "t", "a", id)

    private class FakePaintings(private val rows: List<Painting>) : PaintingSource {
        override suspend fun all(): List<Painting> = rows
        override suspend fun byId(id: Int): Painting? = rows.firstOrNull { it.id == id }
    }

    private class FakePoems : PoemSource {
        override suspend fun byIndex(i: Int): Poem? = null
    }

    private class FakeHistory : HistorySource {
        override suspend fun upsert(h: DailyHistory) = Unit
        override suspend fun all(): List<DailyHistory> = emptyList()
    }

    private fun repository(vararg years: Int): DailyRepository {
        val rows = years.flatMap { year -> (0 until EditionIds.SLOTS_PER_YEAR).map { painting(year, it) } }
        return DailyRepository(
            FakePaintings(rows), FakePoems(), FakeHistory(), CompletableDeferred<Unit>().apply { complete(Unit) }
        )
    }

    private fun epoch(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day).toEpochDay()

    @Test
    fun theFirstOfJanuaryComesFromItsOwnYear() = runBlocking {
        val pick = repository(2026, 2027).pickFor(epoch(2027, 1, 1))
        assertEquals(2027, EditionIds.yearOf(pick.painting.id))
    }

    @Test
    fun decemberStillComesFromTheOldYear() = runBlocking {
        val pick = repository(2026, 2027).pickFor(epoch(2026, 12, 1))
        assertEquals(2026, EditionIds.yearOf(pick.painting.id))
    }

    @Test
    fun aMissingYearFallsBackToTheNearestEarlierEdition() = runBlocking {
        val pick = repository(2026).pickFor(epoch(2028, 1, 1))
        assertEquals(2026, EditionIds.yearOf(pick.painting.id))
    }

    @Test
    fun theSameDayIsStableWithinOneEdition() = runBlocking {
        val repo = repository(2026, 2027)
        val day = epoch(2027, 6, 1)
        assertEquals(repo.pickFor(day).painting.id, repo.pickFor(day).painting.id)
    }

    @Test
    fun aLeapDayStillLandsInItsYear() = runBlocking {
        val pick = repository(2026, 2028).pickFor(epoch(2028, 2, 29))
        assertEquals(2028, EditionIds.yearOf(pick.painting.id))
    }
}
