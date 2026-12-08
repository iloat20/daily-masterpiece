package com.dailymasterpiece.app.data.db
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.dailymasterpiece.app.domain.EditionIds
@Database( entities = [Painting::class, Poem::class, DailyHistory::class, ExploreCache::class, Favorite::class], version = AppDatabase.VERSION, exportSchema = true )
abstract class AppDatabase : RoomDatabase() {
    abstract fun paintingDao(): PaintingDao
    abstract fun poemDao(): PoemDao
    abstract fun historyDao(): HistoryDao
    abstract fun exploreDao(): ExploreDao
    abstract fun favoriteDao(): FavoriteDao
    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        /** v3 起 id 带年份，见 [EditionIds]。 */
        const val VERSION = 3
        private const val OFFSET = EditionIds.BASE_YEAR * 1000
        /**
         * v1 -> v2 DDL, extracted verbatim from the migration body so the JVM
         * `MigrationSqlTest` can diff it against the exported v2 schema. The
         * migration behavior itself is unchanged.
         */
        internal const val MIGRATION_1_2_SQL =
            "CREATE TABLE IF NOT EXISTS `favorites` (`paintingId` INTEGER NOT NULL, `savedAt` INTEGER NOT NULL, PRIMARY KEY(`paintingId`))"
        /**
         * v2 -> v3：把 2026 这一年的 0..364 平移到 2026000..2026364。
         * 顺序不能反：画先动，诗跟着动，收藏与历史最后改指向。
         */
        internal val MIGRATION_2_3_SQL: List<String> = listOf(
            "UPDATE `paintings` SET `id` = `id` + $OFFSET",
            "UPDATE `poems` SET `id` = `id` + $OFFSET, `pairIndex` = `pairIndex` + $OFFSET",
            "UPDATE `favorites` SET `paintingId` = `paintingId` + $OFFSET",
            "UPDATE `history` SET `paintingId` = `paintingId` + $OFFSET"
        )
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(MIGRATION_1_2_SQL)
            }
        }
        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3_SQL.forEach { db.execSQL(it) }
            }
        }
        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder( context.applicationContext, AppDatabase::class.java, "daily.db" )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
                    .also { INSTANCE = it } } } }
