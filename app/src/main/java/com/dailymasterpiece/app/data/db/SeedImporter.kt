package com.dailymasterpiece.app.data.db
import android.content.Context
import androidx.core.content.edit
import androidx.room.withTransaction
import com.dailymasterpiece.app.data.content.ContentStore
import com.dailymasterpiece.app.domain.EditionIds
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest
/**
 * Installs one bundle per year. Rows are keyed by the year-bearing id, so a new
 * edition only adds its own 365 rows: older years, and every favourite that
 * points into them, survive untouched. A year that fails validation installs
 * nothing rather than half a calendar.
 */
object SeedImporter {
    private val json = Json { ignoreUnknownKeys = true }
    private const val PREFS = "seed_meta"
    private const val KEY_DIGEST = "asset_digest"
    private const val KEY_DIGEST_PREFIX = "digest_"
    private const val KEY_STAMP = "install_stamp"
    private val importMutex = Mutex()
    @Volatile
    private var verified = false
    /** A downloaded year wins over the bundled one; the digest decides whether to re-import. */
    suspend fun importIfNeeded(context: Context, db: AppDatabase, store: ContentStore? = null) = importMutex.withLock {
        if (verified) return@withLock
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stamp = installStamp(context)
        val years = (store?.installedYears().orEmpty() + EditionIds.BASE_YEAR).sorted()
        if (prefs.getString(KEY_STAMP, null) == stamp && years.all { installed(db, prefs, it) }) {
            verified = true
            return@withLock
        }
        years.forEach { importYear(context, db, store, it, prefs) }
        prefs.edit { putString(KEY_STAMP, stamp) }
        verified = true
    }
    private suspend fun installed(db: AppDatabase, prefs: android.content.SharedPreferences, year: Int): Boolean =
        prefs.getString(KEY_DIGEST_PREFIX + year, null) != null && db.paintingDao().countInYear(
            EditionIds.id(year, 0),
            EditionIds.id(year, EditionIds.SLOTS_PER_YEAR - 1)
        ) == EditionIds.SLOTS_PER_YEAR
    private suspend fun importYear(
        context: Context,
        db: AppDatabase,
        store: ContentStore?,
        year: Int,
        prefs: android.content.SharedPreferences
    ): Boolean {
        val paintingText = store?.paintingsText(year) ?: bundled(context, year, "seed_paintings.json") ?: return false
        val poemText = store?.poemsText(year) ?: bundled(context, year, "seed_poems.json") ?: return false
        val digest = digestOf(paintingText, poemText)
        if (prefs.getString(KEY_DIGEST_PREFIX + year, null) == digest && installed(db, prefs, year)) return false
        val paintings = runCatching {
            json.decodeFromString(ListSerializer(Painting.serializer()), paintingText)
        }.getOrNull() ?: return false
        val poems = runCatching {
            json.decodeFromString(ListSerializer(Poem.serializer()), poemText)
        }.getOrNull() ?: return false
        if (!EditionContent.isValid(year, paintings, poems)) return false
        db.withTransaction {
            db.paintingDao().insertAll(paintings)
            db.poemDao().insertAll(poems)
        }
        prefs.edit {
            putString(KEY_DIGEST_PREFIX + year, digest)
            if (year == EditionIds.BASE_YEAR) putString(KEY_DIGEST, digest)
        }
        return true
    }
    private fun bundled(context: Context, year: Int, name: String): String? =
        if (year == EditionIds.BASE_YEAR) {
            runCatching { context.assets.open(name).bufferedReader().use { it.readText() } }.getOrNull()
        } else null
    private fun installStamp(context: Context): String = runCatching {
        // lastUpdateTime is enough for the fast path: the per-year digest still
        // catches an asset swap that did not come with a reinstall.
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
    }.getOrElse { java.util.UUID.randomUUID().toString() }
    /** Called after a content swap so the next import re-reads the digests. */
    fun invalidate() { verified = false }

    fun importedDigest(context: Context): String? =
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DIGEST, null)
        }.getOrNull()
    private fun digestOf(paintings: String, poems: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(paintings.toByteArray(Charsets.UTF_8))
        md.update(0)
        md.update(poems.toByteArray(Charsets.UTF_8))
        return md.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xff) } } }
