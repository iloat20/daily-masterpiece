package com.dailymasterpiece.app.data.repo
import com.dailymasterpiece.app.data.db.Favorite
import com.dailymasterpiece.app.data.db.FavoriteDao
import com.dailymasterpiece.app.data.db.Painting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
data class FavoriteItem(val painting: Painting, val savedAt: Long)
class FavoritesRepository( private val paintings: PaintingSource, private val dao: FavoriteDao, private val clock: Clock = Clock.systemDefaultZone()
) {
    fun observe(): Flow<List<FavoriteItem>> = dao.observe().map { rows ->
        if (rows.isEmpty()) return@map emptyList()
        // One batch query instead of one SELECT per row; output still follows the
        // DAO row order (savedAt DESC), and ids absent from the dataset stay dropped.
        val byId = paintings.byIds(rows.map { it.paintingId }).associateBy { it.id }
        rows.mapNotNull { row ->
            byId[row.paintingId]?.let { FavoriteItem(it, row.savedAt) } } }
    suspend fun isSaved(id: Int): Boolean = dao.exists(id)
    suspend fun toggle(id: Int, now: Long = clock.millis()): Boolean =
        if (dao.exists(id)) {
            dao.remove(id)
            false
        } else {
            dao.add(Favorite(id, now))
            true } }
