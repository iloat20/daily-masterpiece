package com.dailymasterpiece.app.data.db
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
@Dao
interface PaintingDao {
    @Query("SELECT * FROM paintings ORDER BY id")
    suspend fun getAll(): List<Painting>
    @Query("SELECT * FROM paintings WHERE id = :id")
    suspend fun getById(id: Int): Painting?
    @Query("SELECT * FROM paintings WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Int>): List<Painting>
    @Query("SELECT COUNT(*) FROM paintings")
    suspend fun count(): Int
    @Query("SELECT COUNT(*) FROM paintings WHERE id BETWEEN :from AND :to")
    suspend fun countInYear(from: Int, to: Int): Int
    @Query("DELETE FROM paintings")
    suspend fun deleteAll()
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<Painting>) }
@Dao
interface PoemDao {
    @Query("SELECT * FROM poems WHERE pairIndex = :i")
    suspend fun getByIndex(i: Int): Poem?
    @Query("SELECT * FROM poems WHERE pairIndex IN (:indices)")
    suspend fun getByIndexes(indices: List<Int>): List<Poem>
    @Query("SELECT COUNT(*) FROM poems")
    suspend fun count(): Int
    @Query("DELETE FROM poems")
    suspend fun deleteAll()
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<Poem>) }
@Dao
interface HistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(h: DailyHistory)
    @Query("SELECT * FROM history")
    suspend fun getAll(): List<DailyHistory> }
@Dao
interface FavoriteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(f: Favorite)
    @Query("DELETE FROM favorites WHERE paintingId = :id")
    suspend fun remove(id: Int)
    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE paintingId = :id)")
    suspend fun exists(id: Int): Boolean
    @Query("SELECT * FROM favorites ORDER BY savedAt DESC")
    fun observe(): Flow<List<Favorite>> }
@Dao
interface ExploreDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ExploreCache>)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(items: List<ExploreCache>)
    /** 先删后插包在同一事务里：进程在两步之间被杀也不会留下空 source 缓存。 */
    @Transaction
    suspend fun replaceBySource(key: String, rows: List<ExploreCache>) {
        deleteBySource(key)
        insertAll(rows) }
    @Query("SELECT * FROM explore_cache ORDER BY fetchedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<ExploreCache>
    @Query( "SELECT * FROM explore_cache WHERE source = :key OR source = :bareKey " + "ORDER BY fetchedAt DESC LIMIT :limit" )
    suspend fun bySource(key: String, bareKey: String, limit: Int): List<ExploreCache>
    @Query("DELETE FROM explore_cache WHERE source = :key")
    suspend fun deleteBySource(key: String)
    @Query("DELETE FROM explore_cache WHERE source NOT LIKE '%:%'")
    suspend fun deleteLegacySourceKeys()
    @Query("DELETE FROM explore_cache WHERE fetchedAt < :before")
    suspend fun pruneOlderThan(before: Long)
    @Query("SELECT * FROM explore_cache WHERE sourceId = :id")
    suspend fun byId(id: String): ExploreCache? }
