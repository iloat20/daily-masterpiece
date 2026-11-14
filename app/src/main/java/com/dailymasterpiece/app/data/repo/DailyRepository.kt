package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.db.DailyHistory
import com.dailymasterpiece.app.data.db.HistoryDao
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.PaintingDao
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.db.PoemDao
import com.dailymasterpiece.app.domain.DailySchedule
import com.dailymasterpiece.app.domain.DailySelector
import kotlinx.coroutines.Deferred
import java.time.Clock
import java.time.LocalDate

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
    private val history: HistorySource,
    private val seedReady: Deferred<Unit>,
    // The push scheduler and the UI both use local time; using UTC here made
    // the app show yesterday's painting between midnight and 08:00 in UTC+8.
    private val clock: Clock = Clock.systemDefaultZone()
) {
    fun todayEpochDay(): Long = LocalDate.now(clock).toEpochDay()

    // Seed import runs async at startup; gate reads so the one-shot UI flows
    // don't observe an empty table before import finishes.
    suspend fun hasData(): Boolean {
        seedReady.await()
        return paintings.all().isNotEmpty()
    }

    suspend fun pickFor(epochDay: Long): DailyPick {
        seedReady.await()
        val all = paintings.all()
        check(all.isNotEmpty()) { "seed data is empty; cannot pick a daily painting" }
        // The running order is rebuilt from the dataset, not read from id order:
        // id order is grouped by museum and repeats artists back to back.
        val order = DailySchedule.order(all)
        val n = order.size
        val painting = all[order[DailySelector.paintingIndex(epochDay, n)]]
        val poem = poems.byIndex(painting.id) ?: Poem(0, "", "", "", "", "", painting.id)
        return DailyPick(epochDay, DailySelector.issueLabel(epochDay), painting, poem)
    }

    suspend fun markViewed(epochDay: Long, paintingId: Int) =
        history.upsert(DailyHistory(epochDay, paintingId, System.currentTimeMillis()))

    suspend fun history(): List<DailyHistory> = history.all()
}
