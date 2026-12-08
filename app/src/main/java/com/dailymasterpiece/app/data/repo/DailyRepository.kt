package com.dailymasterpiece.app.data.repo
import com.dailymasterpiece.app.data.db.DailyHistory
import com.dailymasterpiece.app.data.db.HistoryDao
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.PaintingDao
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.db.PoemDao
import com.dailymasterpiece.app.domain.DailySchedule
import com.dailymasterpiece.app.domain.DailySelector
import com.dailymasterpiece.app.domain.EditionIds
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
    /** Batch lookup. The default loops [byId]; Room-backed sources override to issue one query. */
    suspend fun byIds(ids: List<Int>): List<Painting> =
        ids.mapNotNull { byId(it) } }
interface PoemSource {
    suspend fun byIndex(i: Int): Poem?
    suspend fun byIndexes(indices: List<Int>): Map<Int, Poem> =
        indices.mapNotNull { i -> byIndex(i)?.let { i to it } }.toMap() }
interface HistorySource {
    suspend fun upsert(h: DailyHistory)
    suspend fun all(): List<DailyHistory> }
class RoomPaintingSource(private val dao: PaintingDao) : PaintingSource {
    override suspend fun all(): List<Painting> = dao.getAll()
    override suspend fun byId(id: Int): Painting? = dao.getById(id)
    override suspend fun byIds(ids: List<Int>): List<Painting> =
        if (ids.isEmpty()) emptyList() else dao.byIds(ids) }
class RoomPoemSource(private val dao: PoemDao) : PoemSource {
    override suspend fun byIndex(i: Int): Poem? = dao.getByIndex(i)
    override suspend fun byIndexes(indices: List<Int>): Map<Int, Poem> =
        if (indices.isEmpty()) emptyMap() else dao.getByIndexes(indices.distinct()).associateBy { it.pairIndex } }
class RoomHistorySource(private val dao: HistoryDao) : HistorySource {
    override suspend fun upsert(h: DailyHistory) = dao.upsert(h)
    override suspend fun all(): List<DailyHistory> = dao.getAll() }
data class DailyPick(val epochDay: Long, val issue: Int, val painting: Painting, val poem: Poem)
private class SystemDefaultClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()
    override fun withZone(zone: ZoneId): Clock = Clock.system(zone)
    override fun instant(): Instant = Instant.now() }
class DailyRepository( private val paintings: PaintingSource, private val poems: PoemSource, private val history: HistorySource, private val seedReady: Deferred<Unit>, private val clock: Clock = SystemDefaultClock(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    /** 一年一池。缺某年时退回最近的一年，跨年那一刻也有画可看。 */
    private data class Cache(val pools: Map<Int, List<Painting>>, val years: List<Int>) {
        fun poolYear(requested: Int): Int = when {
            pools.containsKey(requested) -> requested
            years.any { it <= requested } -> years.last { it <= requested }
            else -> years.first()
        }
    }
    private val cacheMutex = Mutex()
    private val orderMutex = Mutex()
    @Volatile
    private var cache: Cache? = null
    private val orders = mutableMapOf<Int, List<Int>>()

    /** The seeded years changed under us; the next pick rebuilds from the database. */
    fun invalidateCache() {
        cache = null
        orders.clear()
    }
    fun todayEpochDay(): Long = LocalDate.now(clock).toEpochDay()
    suspend fun hasData(): Boolean {
        seedReady.await()
        return cache() != null }
    /** Pools keyed by the year in the id, built once per database generation. */
    private suspend fun cache(): Cache? = withContext(computeDispatcher) {
        cacheMutex.withLock {
            cache ?: run {
                val all = paintings.all()
                if (all.isEmpty()) null
                else Cache(
                    all.groupBy { EditionIds.yearOf(it.id) },
                    all.map { EditionIds.yearOf(it.id) }.distinct().sorted()
                ).also { cache = it } } } }
    /** Each calendar year hangs its own pool its own way; the base year keeps the printed order. */
    private suspend fun orderFor(poolYear: Int, pool: List<Painting>): List<Int> = orderMutex.withLock {
        orders.getOrPut(poolYear) { DailySchedule.order(pool, poolYear) }
    }
    suspend fun pickFor(epochDay: Long): DailyPick = picks(listOf(epochDay)).single()
    suspend fun picks(epochDays: List<Long>): List<DailyPick> = withContext(computeDispatcher) {
        seedReady.await()
        val base = checkNotNull(cache()) { "seed data is empty; cannot pick a daily painting" }
        val paintings = epochDays.map { day ->
            val year = base.poolYear(EditionIds.yearOfDay(day))
            val pool = base.pools.getValue(year)
            val order = orderFor(year, pool)
            pool[order[DailySelector.paintingIndex(day, pool.size)]] }
        val poemsById = poems.byIndexes(paintings.map { it.id }.distinct())
        epochDays.mapIndexed { index, epochDay ->
            val painting = paintings[index]
            val poem = poemsById[painting.id] ?: Poem(0, "", "", "", "", "", painting.id)
            DailyPick(epochDay, DailySelector.issueLabel(epochDay), painting, poem) } }
    suspend fun allImageUrls(): List<String> = withContext(computeDispatcher) {
        seedReady.await()
        cache()?.pools?.values?.flatMap { pool -> pool.map { it.commonsUrl } }?.distinct().orEmpty() }
    suspend fun markViewed(epochDay: Long, paintingId: Int) = history.upsert(DailyHistory(epochDay, paintingId, clock.millis()))
    suspend fun history(): List<DailyHistory> = history.all() }
