package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.db.DailyHistory
import com.dailymasterpiece.app.data.db.HistoryDao
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.PaintingDao
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.db.PoemDao
import com.dailymasterpiece.app.domain.DailySelector
import java.time.LocalDate
import java.time.ZoneOffset

interface PaintingSource {
    suspend fun all(): List<Painting>
    suspend fun byId(id: Int): Painting?
}

interface PoemSource {
    suspend fun byIndex(i: Int): Poem?
}

interface HistorySource {
    suspend fun upsert(h: DailyHistory)
    suspend fun all(): List<DailyHistory>
}

class RoomPaintingSource(private val dao: PaintingDao) : PaintingSource {
    override suspend fun all(): List<Painting> = dao.getAll()
    override suspend fun byId(id: Int): Painting? = dao.getById(id)
}

class RoomPoemSource(private val dao: PoemDao) : PoemSource {
    override suspend fun byIndex(i: Int): Poem? = dao.getByIndex(i)
}

class RoomHistorySource(private val dao: HistoryDao) : HistorySource {
    override suspend fun upsert(h: DailyHistory) = dao.upsert(h)
    override suspend fun all(): List<DailyHistory> = dao.getAll()
}

data class DailyPick(val epochDay: Long, val issue: Int, val painting: Painting, val poem: Poem)

class DailyRepository(
    private val paintings: PaintingSource,
    private val poems: PoemSource,
    private val history: HistorySource
) {
    fun todayEpochDay(): Long = LocalDate.now(ZoneOffset.UTC).toEpochDay()

    suspend fun hasData(): Boolean = paintings.all().isNotEmpty()

    suspend fun pickFor(epochDay: Long): DailyPick {
        val all = paintings.all()
        val n = all.size
        val idx = DailySelector.paintingIndex(epochDay, n)
        val painting = all[idx]
        val poem = poems.byIndex(idx) ?: Poem(0, "", "", "", "", "", idx)
        return DailyPick(epochDay, DailySelector.issueLabel(epochDay), painting, poem)
    }

    suspend fun markViewed(epochDay: Long, paintingId: Int) =
        history.upsert(DailyHistory(epochDay, paintingId, System.currentTimeMillis()))

    suspend fun history(): List<DailyHistory> = history.all()
}
