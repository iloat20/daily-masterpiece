package com.dailymasterpiece.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PaintingDao {
    @Query("SELECT * FROM paintings ORDER BY id")
    suspend fun getAll(): List<Painting>

    @Query("SELECT * FROM paintings WHERE id = :id")
    suspend fun getById(id: Int): Painting?

    @Query("SELECT COUNT(*) FROM paintings")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<Painting>)
}

@Dao
interface PoemDao {
    @Query("SELECT * FROM poems WHERE pairIndex = :i")
    suspend fun getByIndex(i: Int): Poem?

    @Query("SELECT COUNT(*) FROM poems")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<Poem>)
}

@Dao
interface HistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(h: DailyHistory)

    @Query("SELECT * FROM history")
    suspend fun getAll(): List<DailyHistory>
}

@Dao
interface FavoriteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(f: Favorite)

    @Query("DELETE FROM favorites WHERE paintingId = :id")
    suspend fun remove(id: Int)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE paintingId = :id)")
    suspend fun exists(id: Int): Boolean

    /** Newest first: the strip on the timeline leads with what was just kept. */
    @Query("SELECT * FROM favorites ORDER BY savedAt DESC")
    fun observe(): Flow<List<Favorite>>
}

@Dao
interface ExploreDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ExploreCache>)

    /** Keeps a row another cache key already owns (browse before query). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(items: List<ExploreCache>)

    @Query("SELECT * FROM explore_cache ORDER BY fetchedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<ExploreCache>

    /**
     * Push the cache filter into SQL. The old `recent(400)` copied 400 full
     * rows (including long URLs) into the JVM just to keep 24 of one source,
     * and a busy session could push an older source out of that global window.
     */
    @Query(
        "SELECT * FROM explore_cache WHERE source = :key OR source = :bareKey " +
            "ORDER BY fetchedAt DESC LIMIT :limit"
    )
    suspend fun bySource(key: String, bareKey: String, limit: Int): List<ExploreCache>

    /** Clears stale rows of one key before a fresh result is written. */
    @Query("DELETE FROM explore_cache WHERE source = :key")
    suspend fun deleteBySource(key: String)

    /** Keeps the cache table bounded without deleting a usable offline fallback. */
    @Query("DELETE FROM explore_cache WHERE fetchedAt < :before")
    suspend fun pruneOlderThan(before: Long)

    @Query("SELECT * FROM explore_cache WHERE sourceId = :id")
    suspend fun byId(id: String): ExploreCache?
}
