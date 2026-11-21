package com.dailymasterpiece.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Refresh plumbing shared by the receiver, the app process and WorkManager. */
internal object WidgetSchedule {
    private const val REFRESH_ID = "artwork_widget_refresh"
    private const val DAILY_ID = "artwork_widget_daily"

    /** Re-render now. KEEP coalesces the burst of option changes a resize emits. */
    fun refreshNow(context: Context) {
        if (!hasWidgets(context)) return
        val request = OneTimeWorkRequestBuilder<WidgetUpdateWorker>()
            // Placing a widget is a foreground action: run ahead of the queue,
            // but never fail if the expedited quota is exhausted.
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(REFRESH_ID, ExistingWorkPolicy.KEEP, request)
    }

    fun hasWidgets(context: Context): Boolean =
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, ArtworkWidgetReceiver::class.java))
            .isNotEmpty()

    /**
     * Repairs a panel that is still holding an earlier day's pick.
     *
     * The nightly run is the schedule, but Doze can defer it past the moment
     * the reader first picks the phone up, and a launcher is free to skip its
     * updatePeriodMillis tick — which left yesterday's painting on the wall
     * until something happened to render again. Opening the app is the one
     * signal we are sure of, so it also reconciles the widget. A process that
     * stayed warm overnight never runs DailyApp.onCreate; this check is what
     * makes "first entry of the day" show today's painting either way.
     *
     * Cheap enough to run on every resume: one prefs read and one file stat.
     */
    fun refreshIfStale(context: Context) {
        if (!hasWidgets(context)) return
        val snapshot = WidgetSnapshot.read(context)
        val today = LocalDate.now().toEpochDay()
        // A missing source is the other stale state: the day rolled over but
        // the nightly fetch never landed (or the system swept the cache), so
        // the crop on disk belongs to the previous painting.
        val ready = snapshot != null && snapshot.dayEpoch == today &&
            WidgetImageStore.hasSource(context, snapshot.paintingId)
        if (!ready) refreshNow(context)
    }

    fun ensureDaily(context: Context) {
        // Without a placed widget this ran a daily DB open + seed check for
        // the entire lifetime of the install, and did nothing with the result.
        if (!hasWidgets(context)) {
            cancelDaily(context)
            return
        }
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(millisUntilNextDay(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context)
            // UPDATE keeps the existing period start, so calling this on every
            // launch neither resets the countdown nor drops a pending run.
            .enqueueUniquePeriodicWork(DAILY_ID, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancelDaily(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(DAILY_ID)
    }

    /** The painting changes at midnight; run just after so the wall label matches the date. */
    private fun millisUntilNextDay(): Long {
        val now = LocalDateTime.now()
        val target = LocalTime.of(0, 5)
        var next = now.toLocalDate().atTime(target)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).toMillis()
    }
}

class WidgetUpdateWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    /**
     * Fetch first, compose second.
     *
     * `provideGlance` paints from disk only, so an update that ran before the
     * image was cached would publish a placeholder. Ordering the download here
     * also means the composition that follows is the cheap one — and that the
     * request gets a worker's minutes instead of a broadcast's ten seconds.
     */
    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) {
            if (!WidgetSchedule.hasWidgets(applicationContext)) return@withContext Result.success()
            val snapshot = resolveTodaySnapshot(applicationContext)
            val ready = snapshot != null &&
                WidgetImageStore.ensure(applicationContext, snapshot.paintingId, snapshot.imageUrl)
            // Always re-render: even a failed fetch leaves the placeholder on a
            // panel that would otherwise still be showing yesterday's crop.
            ArtworkWidget().updateAll(applicationContext)
            when {
                snapshot != null && ready -> Result.success()
                // An empty table is usually a seed import that has not finished
                // yet; retrying is what turns it into a painting.
                runAttemptCount >= RETRY_LIMIT -> Result.failure()
                else -> Result.retry()
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "widget refresh failed (attempt $runAttemptCount)", e)
        if (runAttemptCount >= RETRY_LIMIT) Result.failure() else Result.retry()
    }

    private companion object {
        const val TAG = "WidgetUpdateWorker"

        /** ~30 s, 60 s, 120 s, 240 s of exponential backoff before giving up. */
        const val RETRY_LIMIT = 4
    }
}
