package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.db.DailyHistory
import com.dailymasterpiece.app.data.db.HistoryDao
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.PaintingDao
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.db.PoemDao
import com.dailymasterpiece.app.domain.DailySchedule
import com.dailymasterpiece.app.domain.DailySelector
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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

/**
 * A clock that resolves the device zone on every read. `Clock.systemDefaultZone()`
 * snapshots the zone at construction, so a user who travels (or changes the
 * device time zone) would keep rotating paintings on the old date until the
 * process was killed — while the notification scheduler used the new one.
 * Tests can still inject a fixed [Clock].
 */
private class SystemDefaultClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()
    override fun withZone(zone: ZoneId): Clock = Clock.system(zone)
    override fun instant(): Instant = Instant.now()
}

class DailyRepository(
    private val paintings: PaintingSource,
    private val poems: PoemSource,
    private val history: HistorySource,
    private val seedReady: Deferred<Unit>,
    // The push scheduler and the UI both use local time; using UTC here made
    // the app show yesterday's painting between midnight and 08:00 in UTC+8.
    private val clock: Clock = SystemDefaultClock(),
    // Injectable so runTest can schedule the deterministic order computation
    // on the test dispatcher instead of a real Default thread.
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    /** The running order is a pure function of the immutable seed: compute it once per process. */
    private data class Snapshot(val paintings: List<Painting>, val order: List<Int>)

    private val snapshotMutex = Mutex()

    @Volatile
    private var snapshot: Snapshot? = null

    fun todayEpochDay(): Long = LocalDate.now(clock).toEpochDay()

    // Seed import runs async at startup; gate reads so the one-shot UI flows
    // don't observe an empty table before import finishes.
    suspend fun hasData(): Boolean {
        seedReady.await()
        // The 60-second day tick used to run a full 365-row SELECT every time.
        return snapshot() != null
    }

    /** Null when the seed table is empty; computed at most once per process. */
    private suspend fun snapshot(): Snapshot? = withContext(computeDispatcher) {
        snapshotMutex.withLock {
            snapshot ?: run {
                val all = paintings.all()
                if (all.isEmpty()) {
                    null
                } else {
                    // The running order is rebuilt from the dataset, not read
                    // from id order: id order is grouped by museum and repeats
                    // artists back to back.
                    Snapshot(all, DailySchedule.order(all)).also { snapshot = it }
                }
            }
        }
    }

    suspend fun pickFor(epochDay: Long): DailyPick = withContext(computeDispatcher) {
        seedReady.await()
        val s = checkNotNull(snapshot()) { "seed data is empty; cannot pick a daily painting" }
        val n = s.order.size
        val painting = s.paintings[s.order[DailySelector.paintingIndex(epochDay, n)]]
        val poem = poems.byIndex(painting.id) ?: Poem(0, "", "", "", "", "", painting.id)
        DailyPick(epochDay, DailySelector.issueLabel(epochDay), painting, poem)
    }

    /**
     * Every daily image URL, for the offline warm-up. The set is a pure
     * function of the seed snapshot, so the cache can remember it once per
     * process and Wi-Fi can resume after an interrupted preload.
     */
    suspend fun allImageUrls(): List<String> = withContext(computeDispatcher) {
        seedReady.await()
        snapshot()?.paintings?.map { it.commonsUrl }?.distinct().orEmpty()
    }

    suspend fun markViewed(epochDay: Long, paintingId: Int) =
        history.upsert(DailyHistory(epochDay, paintingId, System.currentTimeMillis()))

    suspend fun history(): List<DailyHistory> = history.all()
}
