package com.dailymasterpiece.app.data.db
import android.content.Context
import androidx.core.content.edit
import androidx.room.withTransaction
import com.dailymasterpiece.app.data.content.ContentStore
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
    private const val KEY_STAMP = "install_stamp"
    private val importMutex = Mutex()
    @Volatile
    private var verified = false
    /** A downloaded year wins over the bundled one; the digest decides whether to re-import. */
    suspend fun importIfNeeded(context: Context, db: AppDatabase, store: ContentStore? = null) = importMutex.withLock {
        if (verified) return@withLock
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stamp = installStamp(context)
        val storedStamp = prefs.getString(KEY_STAMP, null)
        val stored = runCatching { prefs.getString(KEY_DIGEST, null) }.getOrNull()
        val expected = prefs.getInt(KEY_COUNT, -1)
        if (storedStamp == stamp && stored != null && expected > 0 && db.paintingDao().count() == expected && db.poemDao().count() == expected
        ) {
            verified = true
            return@withLock }
        val paintingText = store?.paintingsText()
            ?: context.assets.open("seed_paintings.json").bufferedReader().use { it.readText() }
        val poemText = store?.poemsText()
            ?: context.assets.open("seed_poems.json").bufferedReader().use { it.readText() }
        val digest = digestOf(paintingText, poemText)
        if (stored == digest && expected > 0 && db.paintingDao().count() == expected && db.poemDao().count() == expected
        ) {
            verified = true
            prefs.edit { putString(KEY_STAMP, stamp) }
            return@withLock }
        val paintings = json.decodeFromString(ListSerializer(Painting.serializer()), paintingText)
        val poems = json.decodeFromString(ListSerializer(Poem.serializer()), poemText)
        require(paintings.size == poems.size) { "seed assets must contain the same number of paintings and poems" }
        db.withTransaction {
            // REPLACE only overwrites ids present in the new asset; retired
            // works would otherwise survive an upgrade and re-enter the
            // deterministic 365-day rotation. Clear both tables first.
            db.paintingDao().deleteAll()
            db.poemDao().deleteAll()
            db.paintingDao().insertAll(paintings)
            db.poemDao().insertAll(poems) }
        prefs.edit { putString(KEY_DIGEST, digest); putInt(KEY_COUNT, paintings.size); putString(KEY_STAMP, stamp) }
        verified = true }
    private fun installStamp(context: Context): String = runCatching {
        // lastUpdateTime is enough for the fast path: the content digest below
        // still catches an asset swap that did not come with a reinstall.
        // (AssetInputStream.available() is not the asset length and opening
        // both JSON files here doubled the start-up reads.)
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
