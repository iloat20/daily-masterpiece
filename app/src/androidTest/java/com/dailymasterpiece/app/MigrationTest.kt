package com.dailymasterpiece.app

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dailymasterpiece.app.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * v1 -> v2 migration instrumentation test.
 *
 * Flow:
 *  1. Build an empty v1 database via [MigrationTestHelper], insert one legal row
 *     into each v1 table (respecting NOT NULL / primary-key constraints).
 *  2. Re-open at v2, run `AppDatabase.MIGRATION_1_2` and let the helper validate
 *     the resulting schema against the exported v2 schema (`2.json`).
 *  3. Assert the new `favorites` table is usable (insert + query one row).
 *  4. Assert every v1 row survived the migration.
 *
 * NOTE: this test needs a connected device or emulator. The session that authored
 * it had no device/emulator attached, so it was **not executed** here; only the
 * JVM-side [com.dailymasterpiece.app.MigrationSqlTest] runs locally.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = AppDatabase::class.java
    )

    @Test
    @Throws(IOException::class)
    fun migrate1To2_createsFavoritesTableAndPreservesV1Rows() {
        // 1. Empty v1 database, one legal row per v1 table.
        val v1 = helper.createDatabase(DB_NAME, 1)
        v1.execSQL(
            "INSERT INTO paintings (`id`,`title`,`titleEn`,`artist`,`artistEn`,`year`,`medium`,`size`,`museum`,`department`,`accession`,`category`,`description`,`commonsUrl`,`imageWidth`,`imageHeight`,`imageBytes`) " +
                "VALUES (1, '月与夜', 'Moon and Night', '画家', 'Artist', '1880', 'oil on canvas', '50x60', '美术馆', '绘画部', 'ACC-1', '油画', '测试描述', 'https://example.test/img', 1, 1, 1)"
        )
        v1.execSQL(
            "INSERT INTO poems (`id`,`line`,`dynasty`,`author`,`title`,`appreciation`,`pairIndex`) " +
                "VALUES (1, '床前明月光', '唐', '李白', '静夜思', '评语', 0)"
        )
        v1.execSQL(
            "INSERT INTO `history` (`epochDay`,`paintingId`,`viewedAt`) VALUES (100, 1, 1700000000000)"
        )
        v1.execSQL(
            "INSERT INTO explore_cache (`sourceId`,`source`,`title`,`artist`,`imageUrl`,`printUrl`,`category`,`fetchedAt`) " +
                "VALUES ('s1', 'smithsonian:x', '展品', '作者', 'https://example.test/i', 'https://example.test/p', '油画', 1700000000000)"
        )
        v1.close()

        // 2. Migrate to v2; the helper validates the schema against 2.json.
        val v2 = helper.runMigrationsAndValidate(DB_NAME, 2, true, AppDatabase.MIGRATION_1_2)

        // 3. `favorites` must be usable: insert one row and read it back.
        v2.execSQL("INSERT INTO favorites (`paintingId`,`savedAt`) VALUES (7, 1700000000001)")
        v2.query("SELECT COUNT(*) FROM favorites").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getLong(0))
        }

        // 4. The four v1 rows must still be present after migration.
        assertEquals(1, v2.countOf("paintings"))
        assertEquals(1, v2.countOf("poems"))
        assertEquals(1, v2.countOf("`history`"))
        assertEquals(1, v2.countOf("explore_cache"))

        // Spot-check surviving content, not just row counts.
        v2.query("SELECT `title` FROM paintings WHERE `id` = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("月与夜", cursor.getString(0))
        }
        v2.query("SELECT `paintingId` FROM `history` WHERE `epochDay` = 100").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getLong(0))
        }

        v2.close()
    }

    private fun SupportSQLiteDatabase.countOf(table: String): Long =
        query("SELECT COUNT(*) FROM $table").use { cursor ->
            cursor.moveToFirst()
            cursor.getLong(0)
        }

    private companion object {
        const val DB_NAME = "daily.db"
    }
}
