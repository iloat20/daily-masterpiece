package com.dailymasterpiece.app.data.db

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest

object SeedImporter {
    private val json = Json { ignoreUnknownKeys = true }
    private const val PREFS = "seed_meta"
    private const val KEY_DIGEST = "asset_digest"
    private const val KEY_COUNT = "asset_count"

    // DailyApp, the notification worker and the widget all reach the seed on
    // their own. Without a gate they can parse 730 objects and open three
    // competing Room transactions at the same time on a cold start.
    private val importMutex = Mutex()

    // Once this process has verified the seed, the check does not need to run
    // again. It costs two asset reads plus a SHA-256 of ~510 KB, and the widget
    // pays it inside a render — that is time the launcher spends on an empty
    // cell. Nothing else in the process rewrites the tables, so a memo per
    // process is safe; a cold start simply re-verifies.
    @Volatile
    private var verified = false

    /**
     * Reads the two assets cheaply and only deserialises them when the content
     * digest or the row counts say the database is stale.
     *
     * The digest is SHA-256, not `String.hashCode()`: a 32-bit linear hash can
     * collide, which would make a corrected dataset look "already imported"
     * forever. The old installs stored that hash as an Int, so the `getString`
     * probe fails once and re-imports — the intended one-time migration.
     */
    suspend fun importIfNeeded(context: Context, db: AppDatabase) = importMutex.withLock {
        if (verified) return@withLock
        val paintingText = context.assets.open("seed_paintings.json").bufferedReader().use { it.readText() }
        val poemText = context.assets.open("seed_poems.json").bufferedReader().use { it.readText() }
        val digest = digestOf(paintingText, poemText)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = runCatching { prefs.getString(KEY_DIGEST, null) }.getOrNull()
        val expected = prefs.getInt(KEY_COUNT, -1)

        if (stored == digest && expected > 0 &&
            db.paintingDao().count() == expected && db.poemDao().count() == expected
        ) {
            verified = true
            return@withLock
        }

        // Parse before opening a transaction so malformed assets cannot abort
        // a partially written import.
        val paintings = json.decodeFromString(ListSerializer(Painting.serializer()), paintingText)
        val poems = json.decodeFromString(ListSerializer(Poem.serializer()), poemText)
        require(paintings.size == poems.size) { "seed assets must contain the same number of paintings and poems" }

        db.withTransaction {
            db.paintingDao().insertAll(paintings)
            db.poemDao().insertAll(poems)
        }
        prefs.edit()
            .putString(KEY_DIGEST, digest)
            .putInt(KEY_COUNT, paintings.size)
            .apply()
        verified = true
    }

    /**
     * The digest of the seed last written into Room, or null before the first
     * import. Read by the widget to tell whether its cached pick predates a
     * dataset change — the digest is recorded at import time, so this is a
     * prefs lookup, never a re-hash of the asset.
     */
    fun importedDigest(context: Context): String? =
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DIGEST, null)
        }.getOrNull()

    private fun digestOf(paintings: String, poems: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(paintings.toByteArray(Charsets.UTF_8))
        md.update(0) // separator, so the two assets cannot be swapped
        md.update(poems.toByteArray(Charsets.UTF_8))
        return md.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }
    }
}
