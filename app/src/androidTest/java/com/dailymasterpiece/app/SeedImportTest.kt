package com.dailymasterpiece.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.db.SeedImporter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SeedImportTest {
    @Test
    fun importsSevenPaintingsAndPoems() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).build()
        SeedImporter.importIfNeeded(ctx, db)
        assertEquals(7, db.paintingDao().count())
        assertEquals("麦田与柏树", db.paintingDao().getById(0)?.title)
        assertEquals("苏轼", db.poemDao().getByIndex(0)?.author)
        SeedImporter.importIfNeeded(ctx, db) // 幂等，不重复导入
        assertEquals(7, db.paintingDao().count())
        db.close()
    }
}
