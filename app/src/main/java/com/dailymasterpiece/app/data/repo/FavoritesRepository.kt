package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.db.Favorite
import com.dailymasterpiece.app.data.db.FavoriteDao
import com.dailymasterpiece.app.data.db.Painting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A kept painting, ready to hang: the row plus the painting it points at. */
data class FavoriteItem(val painting: Painting, val savedAt: Long)

/**
 * The reader's own wall. Kept in Room rather than in the daily history: history
 * answers "what was on show that day", favorites answer "what do I want back".
 *
 * Rows are keyed by painting id, and the join drops rows whose painting left
 * the dataset — a rebalanced seed must not leave a thumbnail pointing at nothing.
 */
class FavoritesRepository(
    private val paintings: PaintingSource,
    private val dao: FavoriteDao
) {
    fun observe(): Flow<List<FavoriteItem>> = dao.observe().map { rows ->
        rows.mapNotNull { row ->
            paintings.byId(row.paintingId)?.let { FavoriteItem(it, row.savedAt) }
        }
    }

    suspend fun isSaved(id: Int): Boolean = dao.exists(id)

    /** Returns the state after the flip, so the UI never has to guess. */
    suspend fun toggle(id: Int, now: Long = System.currentTimeMillis()): Boolean =
        if (dao.exists(id)) {
            dao.remove(id)
            false
        } else {
            dao.add(Favorite(id, now))
            true
        }
}
