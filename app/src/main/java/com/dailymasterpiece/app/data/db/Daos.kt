package com.dailymasterpiece.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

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
interface ExploreDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ExploreCache>)

    @Query("SELECT * FROM explore_cache ORDER BY fetchedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<ExploreCache>

    @Query("SELECT * FROM explore_cache WHERE sourceId = :id")
    suspend fun byId(id: String): ExploreCache?
}
