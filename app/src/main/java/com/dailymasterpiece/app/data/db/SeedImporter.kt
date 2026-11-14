package com.dailymasterpiece.app.data.db

import android.content.Context
import androidx.room.withTransaction
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

object SeedImporter {
    private val json = Json { ignoreUnknownKeys = true }
    private const val PREFS = "seed_meta"
    private const val KEY_DIGEST = "asset_digest"

    suspend fun importIfNeeded(context: Context, db: AppDatabase) {
        val paintingText = context.assets.open("seed_paintings.json").bufferedReader().use { it.readText() }
        val poemText = context.assets.open("seed_poems.json").bufferedReader().use { it.readText() }
        // Parse before opening a transaction so malformed assets cannot abort
        // a partially written import.
        val paintings = json.decodeFromString(ListSerializer(Painting.serializer()), paintingText)
        val poems = json.decodeFromString(ListSerializer(Poem.serializer()), poemText)
        require(paintings.size == poems.size) { "seed assets must contain the same number of paintings and poems" }

        // M2: comparing against the asset size (instead of `count() > 0`)
        // upgrades old installs automatically — the M1 7-painting database is
        // re-seeded to 365. Room REPLACE keeps ids 0..6 stable, so existing
        // DailyHistory read marks still point at the right works. A partial
        // import is repaired by the same check.
        //
        // A row count alone cannot see content fixes (cleaned size strings,
        // corrected titles), so the asset digest is stored too: any seed edit
        // re-imports once on the next launch, unchanged assets stay a no-op.
        val digest = 31 * paintingText.hashCode() + poemText.hashCode()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val upToDate = db.paintingDao().count() == paintings.size &&
            db.poemDao().count() == poems.size &&
            prefs.getInt(KEY_DIGEST, 0) == digest
        if (upToDate) return

        db.withTransaction {
            db.paintingDao().insertAll(paintings)
            db.poemDao().insertAll(poems)
        }
        prefs.edit().putInt(KEY_DIGEST, digest).apply()
    }
}
