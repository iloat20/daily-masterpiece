package com.dailymasterpiece.app.data.db
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
@Database( entities = [Painting::class, Poem::class, DailyHistory::class, ExploreCache::class, Favorite::class], version = 2, exportSchema = true )
abstract class AppDatabase : RoomDatabase() {
    abstract fun paintingDao(): PaintingDao
    abstract fun poemDao(): PoemDao
    abstract fun historyDao(): HistoryDao
    abstract fun exploreDao(): ExploreDao
    abstract fun favoriteDao(): FavoriteDao
    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        /**
         * v1 -> v2 DDL, extracted verbatim from the migration body so the JVM
         * `MigrationSqlTest` can diff it against the exported v2 schema. The
         * migration behavior itself is unchanged.
         */
        internal const val MIGRATION_1_2_SQL =
            "CREATE TABLE IF NOT EXISTS `favorites` (`paintingId` INTEGER NOT NULL, `savedAt` INTEGER NOT NULL, PRIMARY KEY(`paintingId`))"
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(MIGRATION_1_2_SQL)
            }
        }
        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder( context.applicationContext, AppDatabase::class.java, "daily.db" ).addMigrations(MIGRATION_1_2).build()
                    .also { INSTANCE = it } } } }
