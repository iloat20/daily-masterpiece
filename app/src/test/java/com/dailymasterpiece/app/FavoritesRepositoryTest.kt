package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Favorite
import com.dailymasterpiece.app.data.db.FavoriteDao
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.repo.FavoritesRepository
import com.dailymasterpiece.app.data.repo.PaintingSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** In-memory stand-in for the Room DAO: same REPLACE semantics, no SQLite. */
class FakeFavoriteDao : FavoriteDao {
    private val rows = MutableStateFlow<List<Favorite>>(emptyList())

    val stored: List<Favorite> get() = rows.value

    override suspend fun add(f: Favorite) {
        // INSERT OR REPLACE: saving twice must not produce two rows.
        rows.value = rows.value.filterNot { it.paintingId == f.paintingId } + f
    }

    override suspend fun remove(id: Int) {
        rows.value = rows.value.filterNot { it.paintingId == id }
    }

    override suspend fun exists(id: Int): Boolean = rows.value.any { it.paintingId == id }

    /** Mirrors the DAO's `ORDER BY savedAt DESC`; the repository does not sort. */
    override fun observe(): Flow<List<Favorite>> = rows.map { list -> list.sortedByDescending { it.savedAt } }
}

/** Counts batch vs single lookups so the N+1 removal can be asserted in tests. */
private class CountingPaintings(private val list: List<Painting>) : PaintingSource {
    var byIdsCalls = 0
    var byIdCalls = 0

    override suspend fun all(): List<Painting> = list

    override suspend fun byId(id: Int): Painting? {
        byIdCalls++
        return list.find { it.id == id }
    }

    override suspend fun byIds(ids: List<Int>): List<Painting> {
        byIdsCalls++
        return list.filter { it.id in ids }
    }
}

class FavoritesRepositoryTest {
    private fun painting(id: Int) =
        Painting(id, "t$id", "en", "a", "ae", "y", "m", "s", "mus", "d", "acc", "油画", "desc", "url", 1, 1, 1)

    @Test
    fun toggleSavesThenUnsavesAndReportsTheResult() = runBlocking {
        val source = FakePaintings(listOf(painting(1)))
        val dao = FakeFavoriteDao()
        val repo = FavoritesRepository(source, dao)

        assertFalse(repo.isSaved(1))
        assertTrue(repo.toggle(1, now = 100L))
        assertTrue(repo.isSaved(1))
        assertEquals(1, dao.stored.size)

        assertFalse(repo.toggle(1, now = 200L))
        assertFalse(repo.isSaved(1))
        assertTrue(dao.stored.isEmpty())
    }

    @Test
    fun savingTwiceKeepsOneRowAndMovesItToTheFront() = runBlocking {
        val source = FakePaintings(listOf(painting(1), painting(2)))
        val dao = FakeFavoriteDao()
        val repo = FavoritesRepository(source, dao)

        repo.toggle(1, now = 100L)
        repo.toggle(2, now = 200L)
        // Saving the same painting again goes through REPLACE, not toggle:
        // toggle would read "already saved" and remove it.
        dao.add(Favorite(1, 300L))

        assertEquals(2, dao.stored.size)
        // Newest first: the re-saved one leads.
        assertEquals(listOf(1, 2), repo.observe().first().map { it.painting.id })
    }

    @Test
    fun rowsWhosePaintingLeftTheDatasetAreDropped() = runBlocking {
        // A rebalanced seed can remove a painting a row still points at; the
        // strip must not render a plate for a work that no longer exists.
        val source = FakePaintings(listOf(painting(1)))
        val dao = FakeFavoriteDao()
        dao.add(Favorite(1, 100L))
        dao.add(Favorite(42, 200L))
        val repo = FavoritesRepository(source, dao)

        val items = repo.observe().first()
        assertEquals(listOf(1), items.map { it.painting.id })
        assertEquals(2, dao.stored.size) // the orphan row is hidden, not deleted
    }

    @Test
    fun observeFetchesAllRowsInOneBatchCallAndKeepsRowOrder() = runBlocking {
        val source = CountingPaintings(listOf(painting(1), painting(2)))
        val dao = FakeFavoriteDao()
        val repo = FavoritesRepository(source, dao)

        dao.add(Favorite(1, 100L))
        dao.add(Favorite(2, 200L))

        val items = repo.observe().first()
        // Newest saved first, same order as the DAO row stream (savedAt DESC).
        assertEquals(listOf(2, 1), items.map { it.painting.id })
        assertEquals(1, source.byIdsCalls)
        assertEquals(0, source.byIdCalls)
    }

    @Test
    fun batchLookupStillDropsIdsMissingFromTheDataset() = runBlocking {
        val source = CountingPaintings(listOf(painting(1)))
        val dao = FakeFavoriteDao()
        dao.add(Favorite(1, 100L))
        dao.add(Favorite(42, 200L))
        val repo = FavoritesRepository(source, dao)

        val items = repo.observe().first()
        assertEquals(listOf(1), items.map { it.painting.id })
        assertEquals(1, source.byIdsCalls)
        assertEquals(0, source.byIdCalls)
    }
}
