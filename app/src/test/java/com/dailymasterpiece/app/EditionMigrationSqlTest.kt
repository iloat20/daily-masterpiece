package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.domain.EditionIds
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * v2 的库里只有 0..364 一圈 id。升到 v3 时，四条 UPDATE 必须一起平移：
 * 画、诗（id 与配对键各一次）、收藏、历史。漏一条，收藏就会指向另一幅画。
 */
class EditionMigrationSqlTest {
    private val offset = EditionIds.BASE_YEAR * 1000

    @Test
    fun migrationMovesEveryReferenceByTheSameOffset() {
        assertEquals(
            listOf(
                "UPDATE `paintings` SET `id` = `id` + $offset",
                "UPDATE `poems` SET `id` = `id` + $offset, `pairIndex` = `pairIndex` + $offset",
                "UPDATE `favorites` SET `paintingId` = `paintingId` + $offset",
                "UPDATE `history` SET `paintingId` = `paintingId` + $offset"
            ),
            AppDatabase.MIGRATION_2_3_SQL
        )
    }

    @Test
    fun theDatabaseVersionIsThree() {
        assertEquals(3, AppDatabase.VERSION)
    }
}
