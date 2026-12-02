package com.dailymasterpiece.app.widget

import android.content.Context
import android.util.Log
import com.dailymasterpiece.app.BuildConfig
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
import java.time.LocalDate

/**
 * Today's painting, flattened into prefs so a routine render never opens Room.
 *
 * A widget update almost always runs in a freshly started process: opening the
 * database, verifying the seed digest and reading all 365 rows cost more than
 * the composition itself, and every one of those milliseconds is time the
 * launcher spends showing an empty cell. The worker writes this record once a
 * day; every later render — a launcher tick, a resize, a re-placement — reads
 * seven strings instead.
 *
 * [imageUrl] is carried as well, because the background fetch needs the source
 * without the row that produced it.
 */
internal data class WidgetSnapshot(
    val dayEpoch: Long,
    val paintingId: Int,
    val title: String,
    val artist: String,
    val museum: String,
    val year: String,
    val imageUrl: String,
    /**
     * Which dataset produced this pick: the APK version plus the digest of the
     * seed last imported into Room. The date alone is not an identity — a
     * release can ship a different dataset, and the same day then resolves to
     * another painting while the panel still holds yesterday's pick.
     */
    val datasetStamp: String,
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

        fun of(pick: DailyPick, datasetStamp: String): WidgetSnapshot = WidgetSnapshot(
            dayEpoch = pick.epochDay,
            paintingId = pick.painting.id,
            title = pick.painting.title,
            artist = pick.painting.artist,
            museum = pick.painting.museum,
            year = pick.painting.year,
            imageUrl = pick.painting.commonsUrl,
            datasetStamp = datasetStamp,
        )

        /** Null when nothing has been resolved yet, or the record is incomplete. */
        fun read(context: Context): WidgetSnapshot? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val day = prefs.getLong(KEY_DAY, Long.MIN_VALUE)
            // id 0 is a valid painting (the seed runs 0..364). Only a missing
            // record may report -1; `<= 0` would resolve the pick on every
            // render whenever the day's painting happened to be the first row.
            val id = prefs.getInt(KEY_ID, -1)
            val url = prefs.getString(KEY_URL, null)
            if (day == Long.MIN_VALUE || id < 0 || url.isNullOrBlank()) return null
            return WidgetSnapshot(
                dayEpoch = day,
                paintingId = id,
                title = prefs.getString(KEY_TITLE, null).orEmpty(),
                artist = prefs.getString(KEY_ARTIST, null).orEmpty(),
                museum = prefs.getString(KEY_MUSEUM, null).orEmpty(),
                year = prefs.getString(KEY_YEAR, null).orEmpty(),
                imageUrl = url,
                datasetStamp = prefs.getString(KEY_STAMP, null).orEmpty(),
            )
        }

        fun write(context: Context, snapshot: WidgetSnapshot) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(KEY_DAY, snapshot.dayEpoch)
                .putInt(KEY_ID, snapshot.paintingId)
                .putString(KEY_TITLE, snapshot.title)
                .putString(KEY_ARTIST, snapshot.artist)
                .putString(KEY_MUSEUM, snapshot.museum)
                .putString(KEY_YEAR, snapshot.year)
                .putString(KEY_URL, snapshot.imageUrl)
                .putString(KEY_STAMP, snapshot.datasetStamp)
                .apply()
        }

        /** The day whose painting the worker has already warmed on disk; 0 when none. */
        fun prewarmDay(context: Context): Long =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_PREWARM_DAY, 0L)

        /** -1 when nothing has been warmed: painting id 0 is a real seed row. */
        fun prewarmId(context: Context): Int =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_PREWARM_ID, -1)

        fun prewarmStamp(context: Context): String =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PREWARM_STAMP, null).orEmpty()

        /** Records the day the on-disk `next_` source belongs to, so a resume can skip the check. */
        fun writePrewarm(context: Context, snapshot: WidgetSnapshot) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(KEY_PREWARM_DAY, snapshot.dayEpoch)
                .putInt(KEY_PREWARM_ID, snapshot.paintingId)
                .putString(KEY_PREWARM_STAMP, snapshot.datasetStamp)
                .apply()
        }

        /**
         * The identity of the data a pick was computed from. `VERSION_CODE`
         * catches a newly installed release before the app has imported its
         * assets; the seed digest catches same-version dataset changes (dev
         * builds, or a re-import triggered by the app). Reading the digest is
         * one prefs lookup — the asset is not hashed again.
         */
        fun currentStamp(context: Context): String =
            "${BuildConfig.VERSION_CODE}:${SeedImporter.importedDigest(context).orEmpty()}"
    }
}

/**
 * Whether a persisted pick still describes [todayEpoch] under [currentStamp].
 *
 * Kept free of Android types so the two failure modes — the day rolled over,
 * and the release changed the dataset — can be unit-tested on the JVM.
 */
internal fun widgetPickIsFresh(
    cachedDay: Long,
    cachedStamp: String,
    todayEpoch: Long,
    currentStamp: String,
): Boolean = cachedDay == todayEpoch && cachedStamp == currentStamp

/** The same test for tomorrow's pre-warmed image. */
internal fun widgetPrewarmIsFresh(
    warmDay: Long,
    warmStamp: String,
    targetDay: Long,
    currentStamp: String,
): Boolean = warmDay == targetDay && warmStamp == currentStamp

/**
 * The pick for [LocalDate.now], memoised in prefs across processes.
 *
 * The database is only touched when the stored record belongs to an earlier
 * day — the one cold path per day, and the one that also covers a day the
 * alarm or the launcher let slip past midnight.
 */
internal suspend fun resolveTodaySnapshot(context: Context): WidgetSnapshot? =
    resolveSnapshot(context, LocalDate.now().toEpochDay(), persist = true)

/**
 * Tomorrow's pick, used to warm its image before the date changes.
 *
 * Deliberately never written to the widget record: that record is what every
 * render reads as "today", and storing a future day there would make the panel
 * show tomorrow's painting a day early.
 */
internal suspend fun resolveTomorrowSnapshot(context: Context): WidgetSnapshot? =
    resolveSnapshot(context, LocalDate.now().plusDays(1).toEpochDay(), persist = false)

private suspend fun resolveSnapshot(context: Context, epochDay: Long, persist: Boolean): WidgetSnapshot? {
    if (persist) {
        WidgetSnapshot.read(context)?.let { cached ->
            if (widgetPickIsFresh(
                    cachedDay = cached.dayEpoch,
                    cachedStamp = cached.datasetStamp,
                    todayEpoch = epochDay,
                    currentStamp = WidgetSnapshot.currentStamp(context),
                )
            ) return cached
        }
    }
    val fresh = withContext(Dispatchers.Default) {
        try {
            val db = AppDatabase.get(context)
            SeedImporter.importIfNeeded(context, db)
            val repo = DailyRepository(
                RoomPaintingSource(db.paintingDao()),
                RoomPoemSource(db.poemDao()),
                RoomHistorySource(db.historyDao()),
                CompletableDeferred(Unit)
            )
            if (repo.hasData()) repo.pickFor(epochDay) else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "could not resolve the pick for day $epochDay", e)
            null
        }
    } ?: return null
    return WidgetSnapshot.of(fresh, WidgetSnapshot.currentStamp(context))
        .also { if (persist) WidgetSnapshot.write(context, it) }
}

private const val TAG = "WidgetSnapshot"
