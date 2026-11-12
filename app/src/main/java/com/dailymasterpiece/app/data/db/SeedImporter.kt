package com.dailymasterpiece.app.data.db

import android.content.Context
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

object SeedImporter {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun importIfNeeded(context: Context, db: AppDatabase) {
        if (db.paintingDao().count() > 0) return
        val paintingText = context.assets.open("seed_paintings.json").bufferedReader().use { it.readText() }
        val poemText = context.assets.open("seed_poems.json").bufferedReader().use { it.readText() }
        db.paintingDao().insertAll(json.decodeFromString(ListSerializer(Painting.serializer()), paintingText))
        db.poemDao().insertAll(json.decodeFromString(ListSerializer(Poem.serializer()), poemText))
    }
}
