package com.dailymasterpiece.app.widget
import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.dailymasterpiece.app.BuildConfig
import com.dailymasterpiece.app.appClock
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.data.repo.DailyPick
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.RoomHistorySource
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate
internal data class WidgetSnapshot( val dayEpoch: Long, val paintingId: Int, val title: String, val artist: String, val museum: String, val year: String, val imageUrl: String, val datasetStamp: String,
) {
    companion object {
        private const val PREFS = "artwork_widget_pick"
        private const val KEY_DAY = "day"
        private const val KEY_ID = "painting_id"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_MUSEUM = "museum"
        private const val KEY_YEAR = "year"
        private const val KEY_URL = "image_url"
        private const val KEY_STAMP = "dataset_stamp"
        private const val KEY_PREWARM_DAY = "prewarm_day"
        private const val KEY_PREWARM_ID = "prewarm_id"
        private const val KEY_PREWARM_STAMP = "prewarm_stamp"
        private const val KEY_PREWARM_URL = "prewarm_url"
        fun of(pick: DailyPick, datasetStamp: String): WidgetSnapshot = WidgetSnapshot( dayEpoch = pick.epochDay, paintingId = pick.painting.id, title = pick.painting.title, artist = pick.painting.artist,
            museum = pick.painting.museum, year = pick.painting.year, imageUrl = pick.painting.commonsUrl, datasetStamp = datasetStamp, )
        fun read(context: Context): WidgetSnapshot? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val day = prefs.getLong(KEY_DAY, Long.MIN_VALUE)
            val id = prefs.getInt(KEY_ID, -1)
            val url = prefs.getString(KEY_URL, null)
            if (day == Long.MIN_VALUE || id < 0 || url.isNullOrBlank()) return null
            return WidgetSnapshot( dayEpoch = day, paintingId = id, title = prefs.getString(KEY_TITLE, null).orEmpty(), artist = prefs.getString(KEY_ARTIST, null).orEmpty(),
                museum = prefs.getString(KEY_MUSEUM, null).orEmpty(), year = prefs.getString(KEY_YEAR, null).orEmpty(), imageUrl = url, datasetStamp = prefs.getString(KEY_STAMP, null).orEmpty(),
            ) }
        fun write(context: Context, snapshot: WidgetSnapshot) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
                putLong(KEY_DAY, snapshot.dayEpoch)
                putInt(KEY_ID, snapshot.paintingId)
                putString(KEY_TITLE, snapshot.title)
                putString(KEY_ARTIST, snapshot.artist)
                putString(KEY_MUSEUM, snapshot.museum)
                putString(KEY_YEAR, snapshot.year)
                putString(KEY_URL, snapshot.imageUrl)
                putString(KEY_STAMP, snapshot.datasetStamp)
            } }
        fun prewarmDay(context: Context): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_PREWARM_DAY, 0L)
        fun prewarmId(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_PREWARM_ID, -1)
        fun prewarmStamp(context: Context): String = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PREWARM_STAMP, null).orEmpty()
        fun prewarmUrl(context: Context): String = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PREWARM_URL, null).orEmpty()
        fun writePrewarm(context: Context, snapshot: WidgetSnapshot) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
                putLong(KEY_PREWARM_DAY, snapshot.dayEpoch)
                putInt(KEY_PREWARM_ID, snapshot.paintingId)
                putString(KEY_PREWARM_STAMP, snapshot.datasetStamp)
                putString(KEY_PREWARM_URL, snapshot.imageUrl)
            } }
        fun currentStamp(context: Context): String =
            "${BuildConfig.VERSION_CODE}:${SeedImporter.importedDigest(context).orEmpty()}" } }
internal fun widgetPickIsFresh( cachedDay: Long, cachedStamp: String, todayEpoch: Long, currentStamp: String, ): Boolean = cachedDay == todayEpoch && cachedStamp == currentStamp
internal fun widgetPrewarmIsFresh( warmDay: Long, warmStamp: String, targetDay: Long, currentStamp: String, ): Boolean = warmDay == targetDay && warmStamp == currentStamp
internal suspend fun resolveTodaySnapshot(context: Context, clock: Clock = context.appClock()): WidgetSnapshot? =
    resolveSnapshot(context, LocalDate.now(clock).toEpochDay(), persist = true, clock = clock)
internal suspend fun resolveTomorrowSnapshot(context: Context, clock: Clock = context.appClock()): WidgetSnapshot? =
    resolveSnapshot(context, LocalDate.now(clock).plusDays(1).toEpochDay(), persist = false, clock = clock)
private suspend fun resolveSnapshot(context: Context, epochDay: Long, persist: Boolean, clock: Clock): WidgetSnapshot? {
    if (persist) {
        WidgetSnapshot.read(context)?.let { cached ->
            if (widgetPickIsFresh( cachedDay = cached.dayEpoch, cachedStamp = cached.datasetStamp, todayEpoch = epochDay, currentStamp = WidgetSnapshot.currentStamp(context), )
            ) return cached } }
    val fresh = withContext(Dispatchers.Default) {
        try {
            val db = AppDatabase.get(context)
            SeedImporter.importIfNeeded(context, db)
            val repo = DailyRepository( RoomPaintingSource(db.paintingDao()), RoomPoemSource(db.poemDao()), RoomHistorySource(db.historyDao()), CompletableDeferred(Unit), clock = clock )
            if (repo.hasData()) repo.pickFor(epochDay) else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "could not resolve the pick for day $epochDay", e)
            null }
    } ?: return null
    return WidgetSnapshot.of(fresh, WidgetSnapshot.currentStamp(context))
        .also { if (persist) WidgetSnapshot.write(context, it) } }
private const val TAG = "WidgetSnapshot"
