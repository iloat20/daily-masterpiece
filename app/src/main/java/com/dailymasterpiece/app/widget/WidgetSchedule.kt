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

    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) {
            if (!WidgetSchedule.hasWidgets(applicationContext)) return@withContext
            // Re-runs provideGlance for every placed widget at its exact size.
            ArtworkWidget().updateAll(applicationContext)
        }
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "widget refresh failed (attempt $runAttemptCount)", e)
        if (runAttemptCount >= 3) Result.failure() else Result.retry()
    }

    private companion object {
        const val TAG = "WidgetUpdateWorker"
    }
}
