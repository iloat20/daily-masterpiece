package com.dailymasterpiece.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.collection.intSetOf
import androidx.glance.appwidget.GlanceAppWidgetManager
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Refresh plumbing shared by the receiver, the app process and WorkManager.
 *
 * Two things keep the panel current: an alarm just after midnight (AlarmManager
 * delivers through Doze, which the old periodic work did not), and a periodic
 * work that survives force-stops and acts as the fallback. The image itself is
 * warmed the evening before, so the midnight flip is a disk-only operation.
 */
internal object WidgetSchedule {
    private const val REFRESH_ID = "artwork_widget_refresh"
    private const val DAILY_ID = "artwork_widget_daily"
    private const val TAG = "WidgetSchedule"
    private const val PREWARM_ID = "artwork_widget_prewarm"
    private const val PREWARM_DAILY_ID = "artwork_widget_prewarm_daily"
    private const val FLIP_REQUEST = 11
    private const val PREFS = "widget_schedule"
    private const val KEY_PLACED = "placed"

    /**
     * The foreground fetch runs on the app's process, not on a job: one at a
     * time, and outliving the activity that triggered it. Twenty seconds is
     * enough for the slowest museum file this app ships (a 420 KB Cleveland
     * `_web` JPEG measures ~7 s here).
     */
    private val foregroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var inlineFetching = false
    private const val INLINE_FETCH_BUDGET_MS = 20_000L

    /** The midnight alarm's action; handled by [WidgetFlipReceiver]. */
    const val ACTION_WIDGET_FLIP = "com.dailymasterpiece.app.action.WIDGET_FLIP"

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

    /**
     * Refresh the launcher's widget-picker previews from the real composition.
     *
     * Android 15 asks the widget provider for generated previews; the request
     * is rate-limited by the OS, so this is fired on placement and once per
     * daily refresh, never from a composition or a resize.
     */
    fun publishPreviews(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        publishPreviewsApi35(context)
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun publishPreviewsApi35(context: Context) {
        val ids = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, ArtworkWidgetReceiver::class.java))
        if (ids.isEmpty()) return
        foregroundScope.launch {
            runCatching {
                GlanceAppWidgetManager(context).setWidgetPreviews(
                    ArtworkWidgetReceiver::class,
                    intSetOf(*ids)
                )
            }.onFailure { Log.w(TAG, "widget preview refresh skipped", it) }
        }
    }

    fun hasWidgets(context: Context): Boolean =
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, ArtworkWidgetReceiver::class.java))
            .isNotEmpty()

    /**
     * Repairs a panel that is still holding an earlier day's pick.
     *
     * The midnight alarm and the fallback work are the schedule, but neither
     * is certain: the alarm can be lost to a force-stop and the periodic work
     * to an OEM's job killer. Opening the app is the one signal we are sure of,
     * and a warm process never re-runs DailyApp.onCreate — so the resume
     * check is what makes the first entry of a new day show today's painting.
     *
     * Cheap enough to run on every resume: one prefs read and one file stat.
     */
    fun refreshIfStale(context: Context) {
        if (!hasWidgets(context)) return
        val snapshot = WidgetSnapshot.read(context)
        val today = LocalDate.now().toEpochDay()
        // A missing source is the other stale state: the day rolled over but
        // the nightly fetch never landed (or the app data was cleared), so
        // the crop on disk belongs to the previous painting.
        val ready = snapshot != null &&
            widgetPickIsFresh(
                cachedDay = snapshot.dayEpoch,
                cachedStamp = snapshot.datasetStamp,
                todayEpoch = today,
                currentStamp = WidgetSnapshot.currentStamp(context),
            ) && WidgetImageStore.hasSource(context, snapshot.paintingId)
        if (ready) {
            // Source exists, but the panel can still be holding a crop baked
            // by an old render version or a stale label. A disk-only updateAll
            // is cheap; if the source turns out corrupt, the composition drops
            // it and fetches again instead of waiting for the next launcher
            // tick. Then spend the rest of the wake-up on tomorrow.
            refreshInline(context)
            prewarmIfNeeded(context)
        } else {
            refreshNow(context)
            // Second, independent channel: the reader is in the app, so the
            // process is foreground and no Doze window, frozen job queue or
            // ten-second broadcast clock can stop this one. Opening the app is
            // the one signal a widget can count on.
            refreshInline(context)
        }
    }

    /**
     * Fetches today's source on the app's own coroutine.
     *
     * The worker has a longer budget than a render and survives the screen
     * being off, but it is still a scheduled job: OEM battery managers and a
     * force-stopped app can postpone it for days. A foreground process is not
     * subject to any of that, so an app that has just been opened is the
     * cheapest place to repair a panel that never got its painting.
     */
    fun refreshInline(context: Context) {
        if (!hasWidgets(context)) return
        if (inlineFetching) return
        inlineFetching = true
        foregroundScope.launch {
            try {
                val snapshot = resolveTodaySnapshot(context) ?: return@launch
                if (WidgetImageStore.hasSource(context, snapshot.paintingId)) {
                    // The bytes are here but the panel may still be showing
                    // yesterday (a stamp/day rollover) or a placeholder from the
                    // previous painting: re-rendering is a cheap disk-only pass,
                    // and it makes opening the app align the panel even when the
                    // expedited worker is delayed.
                    runCatching { ArtworkWidget().updateAll(context) }
                    return@launch
                }
                WidgetImageStore.ensure(
                    context,
                    snapshot.paintingId,
                    snapshot.imageUrl,
                    INLINE_FETCH_BUDGET_MS
                )
                runCatching { ArtworkWidget().updateAll(context) }
                runCatching { prewarmNext(context) }
            } finally {
                inlineFetching = false
            }
        }
    }

    /**
     * The 今日 page has today's painting on the wall: give those pixels to the panel.
     *
     * The inline fetch above can only spend twenty seconds, and on a museum host
     * that re-renders a 14 645px master at every size (Rijks: 2.6–7.7 s for a cold
     * 800px) the candidate chain can miss the whole budget. The worker then sits
     * behind its retry backoff, which is the minutes-long blank the owner sees
     * after opening the app. But by this point Coil has already downloaded and
     * decoded the very same painting at 1080px — so the panel takes that bitmap
     * instead of asking the museum a second time, writes it as today's source and
     * re-renders immediately.
     *
     * The snapshot check is what keeps an archived day (the timeline's "yesterday"
     * revisit) from writing a different painting into today's slot.
     */
    fun onTodayPaintingLoaded(context: Context, paintingId: Int, source: Bitmap) {
        if (!hasWidgets(context)) return
        foregroundScope.launch {
            try {
                val snapshot = resolveTodaySnapshot(context) ?: return@launch
                if (snapshot.paintingId != paintingId) return@launch
                if (WidgetImageStore.hasSource(context, paintingId)) {
                    // Same painting, but the panel's label or day may be stale;
                    // one disk-only re-render costs nothing and guarantees the
                    // panel matches the wall the moment the reader sees it.
                    runCatching { ArtworkWidget().updateAll(context) }
                    return@launch
                }
                val record = WidgetImageStore.storeFromApp(context, paintingId, source)
                if (record.state == WidgetFetchState.READY) {
                    runCatching { ArtworkWidget().updateAll(context) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not hand the painting to the widget", e)
            }
        }
    }

    /**
     * Makes sure tomorrow's image is already on disk.
     *
     * The pre-warm is what removes the blank panel from the rollover: done in
     * the evening, the midnight flip only decodes and crops. The check is a
     * prefs read plus one file stat, so every resume can afford it.
     */
    fun prewarmIfNeeded(context: Context) {
        if (!hasWidgets(context)) return
        val tomorrow = LocalDate.now().plusDays(1).toEpochDay()
        val id = WidgetSnapshot.prewarmId(context)
        val warmed = id >= 0 && widgetPrewarmIsFresh(
            warmDay = WidgetSnapshot.prewarmDay(context),
            warmStamp = WidgetSnapshot.prewarmStamp(context),
            targetDay = tomorrow,
            currentStamp = WidgetSnapshot.currentStamp(context),
        ) && WidgetImageStore.hasPrewarm(context, id)
        if (!warmed) prewarmNow(context)
    }

    fun prewarmNow(context: Context) {
        if (!hasWidgets(context)) return
        val request = OneTimeWorkRequestBuilder<WidgetPrewarmWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(PREWARM_ID, ExistingWorkPolicy.KEEP, request)
    }

    fun ensureDaily(context: Context) {
        // Right after BOOT_COMPLETED the launcher has not bound yet and
        // getAppWidgetIds is momentarily empty. Remembering that a panel was
        // once placed is what keeps the midnight alarm alive across a reboot.
        val placed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_PLACED, false) || hasWidgets(context)
        // Without a placed widget this ran a daily DB open + seed check for
        // the entire lifetime of the install, and did nothing with the result.
        if (!placed) {
            cancelDaily(context)
            return
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PLACED, true).apply()
        // The alarm is the real schedule: it fires through Doze. The periodic
        // work stays as a fallback for a device where the alarm was lost
        // (force-stop) and for the day the app is not opened at all.
        scheduleFlip(context)
        val nightly = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(millisUntilLocalTime(0, 5), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context)
            // UPDATE keeps the existing period start, so calling this on every
            // launch neither resets the countdown nor drops a pending run.
            .enqueueUniquePeriodicWork(DAILY_ID, ExistingPeriodicWorkPolicy.UPDATE, nightly)
        val evening = PeriodicWorkRequestBuilder<WidgetPrewarmWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(millisUntilLocalTime(20, 0), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(PREWARM_DAILY_ID, ExistingPeriodicWorkPolicy.UPDATE, evening)
    }

    fun cancelDaily(context: Context) {
        alarmManager(context)?.cancel(flipIntent(context))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_PLACED).apply()
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(DAILY_ID)
        wm.cancelUniqueWork(PREWARM_DAILY_ID)
        wm.cancelUniqueWork(PREWARM_ID)
    }

    /** The alarm fired: flip the panel now and re-arm for tomorrow. */
    fun onFlip(context: Context) {
        // Re-arm first — a slow worker must never be able to leave the next
        // midnight unscheduled.
        scheduleFlip(context)
        refreshNow(context)
    }

    /**
     * The painting changes at midnight; run just after so the wall label
     * matches the date. AlarmManager is used rather than a work request because
     * a periodic work sits in Doze's queue for an unbounded time.
     */
    private fun scheduleFlip(context: Context) {
        val am = alarmManager(context) ?: return
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + millisUntilLocalTime(0, 5),
            flipIntent(context)
        )
    }

    private fun flipIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            FLIP_REQUEST,
            Intent(context, WidgetFlipReceiver::class.java).setAction(ACTION_WIDGET_FLIP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun alarmManager(context: Context): AlarmManager? =
        context.getSystemService(AlarmManager::class.java)

    /** Milliseconds from now to the next local [hour]:[minute]. */
    private fun millisUntilLocalTime(hour: Int, minute: Int): Long {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(LocalTime.of(hour, minute))
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).toMillis()
    }
}

/** Delivers [WidgetSchedule.ACTION_WIDGET_FLIP]; the work itself stays off the broadcast. */
class WidgetFlipReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == WidgetSchedule.ACTION_WIDGET_FLIP) {
            runCatching { WidgetSchedule.onFlip(context) }
                .onFailure { Log.e("WidgetFlipReceiver", "flip failed", it) }
        }
    }
}

/**
 * Makes sure tomorrow's source is on disk and recorded.
 *
 * Shared by the evening periodic run and the post-refresh tap so both paths
 * agree on what "warmed" means. Returns true when the bytes are cached.
 */
internal suspend fun prewarmNext(context: Context): Boolean {
    val targetDay = LocalDate.now().plusDays(1).toEpochDay()
    val cachedDay = WidgetSnapshot.prewarmDay(context)
    val cachedId = WidgetSnapshot.prewarmId(context)
    if (cachedId >= 0 && widgetPrewarmIsFresh(
            warmDay = cachedDay,
            warmStamp = WidgetSnapshot.prewarmStamp(context),
            targetDay = targetDay,
            currentStamp = WidgetSnapshot.currentStamp(context),
        ) && WidgetImageStore.hasPrewarm(context, cachedId)
    ) {
        return true
    }
    val snapshot = resolveTomorrowSnapshot(context) ?: return false
    if (!WidgetImageStore.prewarm(context, snapshot.paintingId, snapshot.imageUrl)) return false
    WidgetSnapshot.writePrewarm(context, snapshot)
    return true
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
     *
     * By midnight the source is normally the evening pre-warm, so this path
     * is disk-only and the flip is immediate.
     */
    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) {
            if (!WidgetSchedule.hasWidgets(applicationContext)) return@withContext Result.success()
            val snapshot = resolveTodaySnapshot(applicationContext)
            val ready = snapshot != null &&
                WidgetImageStore.ensure(
                    applicationContext,
                    snapshot.paintingId,
                    snapshot.imageUrl,
                    WidgetImageStore.WORKER_FETCH_BUDGET_MS
                ).state == WidgetFetchState.READY
            // Always re-render: even a failed fetch leaves the placeholder on a
            // panel that would otherwise still be showing yesterday's crop.
            ArtworkWidget().updateAll(applicationContext)
            // The real composition is also what Android 15 shows in the widget
            // picker; refresh it once per daily pass.
            runCatching { WidgetSchedule.publishPreviews(applicationContext) }
            // Warm tomorrow while this worker is already awake and the panel is
            // painted. Best effort: a failed pre-warm must not fail today.
            runCatching { prewarmNext(applicationContext) }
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

/**
 * Downloads tomorrow's painting, so midnight never waits on a museum host.
 */
class WidgetPrewarmWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) {
            if (!WidgetSchedule.hasWidgets(applicationContext)) return@withContext Result.success()
            if (prewarmNext(applicationContext)) Result.success() else retryOrGiveUp()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "pre-warm failed (attempt $runAttemptCount)", e)
        retryOrGiveUp()
    }

    private fun retryOrGiveUp(): Result =
        if (runAttemptCount >= RETRY_LIMIT) Result.failure() else Result.retry()

    private companion object {
        const val TAG = "WidgetPrewarmWorker"
        const val RETRY_LIMIT = 4
    }
}
