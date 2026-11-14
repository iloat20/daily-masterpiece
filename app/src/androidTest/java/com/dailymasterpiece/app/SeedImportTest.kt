package com.dailymasterpiece.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.db.DailyHistory
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.db.SeedImporter
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SeedImportTest {
    private fun Context.asset(name: String): String = assets.open(name).bufferedReader().use { it.readText() }

    @Test
    fun imports365PaintingsAndPoems() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).build()
        SeedImporter.importIfNeeded(ctx, db)
        assertEquals(365, db.paintingDao().count())
        assertEquals(365, db.poemDao().count())
        assertEquals("麦田与柏树", db.paintingDao().getById(0)?.title)
        assertEquals("苏轼", db.poemDao().getByIndex(0)?.author)
        SeedImporter.importIfNeeded(ctx, db) // idempotent
        assertEquals(365, db.paintingDao().count())
        db.close()
    }

    @Test
    fun upgradesOldSevenItemDatabaseAndKeepsReadHistory() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).build()
        val json = Json { ignoreUnknownKeys = true }
        val paintings = json.decodeFromString(ListSerializer(Painting.serializer()), ctx.asset("seed_paintings.json"))
        val poems = json.decodeFromString(ListSerializer(Poem.serializer()), ctx.asset("seed_poems.json"))
        db.paintingDao().insertAll(paintings.take(7))
        db.poemDao().insertAll(poems.take(7))
        db.historyDao().upsert(DailyHistory(20000L, 0, 1L))

        SeedImporter.importIfNeeded(ctx, db)

        assertEquals(365, db.paintingDao().count())
        assertEquals(365, db.poemDao().count())
        assertEquals(1, db.historyDao().getAll().size) // read marks survive the upgrade
        assertEquals(0, db.historyDao().getAll().first().paintingId)
        db.close()
    }
}
