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
import androidx.core.content.edit
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dailymasterpiece.app.appClock
import com.dailymasterpiece.app.data.content.ContentFlags
import com.dailymasterpiece.app.data.content.ContentStore
import com.dailymasterpiece.app.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
internal object WidgetSchedule {
    private const val REFRESH_ID = "artwork_widget_refresh"
    private const val DAILY_ID = "artwork_widget_daily"
    private const val TAG = "WidgetSchedule"
    private const val PREWARM_ID = "artwork_widget_prewarm"
    private const val PREWARM_DAILY_ID = "artwork_widget_prewarm_daily"
    private const val FLIP_REQUEST = 11
    private const val PREFS = "widget_schedule"
    private const val KEY_PLACED = "placed"
    /** WorkManager 入参键：本次刷新是否由用户在场/主动触发；缺省按后台路径处理。 */
    internal const val KEY_USER_INITIATED = "widget.user_initiated"
    private val foregroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inlineFetching = AtomicBoolean(false)
    private const val INLINE_FETCH_BUDGET_MS = 20_000L
    const val ACTION_WIDGET_FLIP = "com.dailymasterpiece.app.action.WIDGET_FLIP"
    /**
     * 入队一次性刷新。[userInitiated] 为 true 时表示用户在场/主动触发，worker 放行移动数据；
     * 后台定时、预热、广播等路径保持默认 false，仍走严格非计费门禁。
     */
    fun refreshNow(context: Context, userInitiated: Boolean = false) {
        if (!hasWidgets(context)) return
        val request = OneTimeWorkRequestBuilder<WidgetUpdateWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(refreshWorkData(userInitiated))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(REFRESH_ID, ExistingWorkPolicy.KEEP, request) }
    private const val REFRESH_LATER_ID = "artwork_widget_refresh_later"
    private const val RETRY_PREFS = "widget_retry"
    internal const val HEALING_LIMIT = 6

    /**
     * 取图失败后隔一会儿自己再试一次，而不是等下一次系统广播或用户点开应用。
     * 每天每幅画最多 [HEALING_LIMIT] 次：断网时宁可停在「无网络 · 待联网」，
     * 也不要每 20 秒空转一次。
     */
    fun refreshSoon(context: Context, paintingId: Int, delaySeconds: Long = 20L) {
        if (!hasWidgets(context) || paintingId < 0) return
        // 远端灰度：内容清单里把 widget.auto_heal 关掉，就退回“只在整点刷新”，
        // 不必为停掉一条自愈路径发一次版。
        if (!ContentFlags.on(ContentStore(context).flags(), ContentFlags.WIDGET_AUTO_HEAL)) return
        val today = LocalDate.now(context.appClock()).toEpochDay()
        val prefs = context.getSharedPreferences(RETRY_PREFS, Context.MODE_PRIVATE)
        val key = "retry_${today}_$paintingId"
        val used = prefs.getInt(key, 0)
        if (used >= HEALING_LIMIT) return
        prefs.edit { putInt(key, used + 1) }
        WidgetTrace.event("HEAL", "painting=$paintingId attempt=${used + 1} delay=${delaySeconds}s")
        val request = OneTimeWorkRequestBuilder<WidgetUpdateWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setInputData(refreshWorkData(userInitiated = true))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(REFRESH_LATER_ID, ExistingWorkPolicy.REPLACE, request) }

    fun publishPreviews(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        publishPreviewsApi35(context) }
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun publishPreviewsApi35(context: Context) {
        val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, ArtworkWidgetReceiver::class.java))
        if (ids.isEmpty()) return
        foregroundScope.launch {
            runCatchingCancellable {
                GlanceAppWidgetManager(context).setWidgetPreviews( ArtworkWidgetReceiver::class, intSetOf(*ids) )
            }.onFailure { Log.w(TAG, "widget preview refresh skipped", it) } } }
    fun hasWidgets(context: Context): Boolean = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, ArtworkWidgetReceiver::class.java)).isNotEmpty()
    fun refreshIfStale(context: Context, foreground: Boolean = false) {
        if (!hasWidgets(context)) return
        val snapshot = WidgetSnapshot.read(context)
        val today = LocalDate.now(context.appClock()).toEpochDay()
        val ready = snapshot != null &&
            widgetPickIsFresh( cachedDay = snapshot.dayEpoch, cachedStamp = snapshot.datasetStamp, todayEpoch = today, currentStamp = WidgetSnapshot.currentStamp(context),
            ) && WidgetImageStore.hasSource(context, snapshot.paintingId, snapshot.imageUrl)
        if (ready) {
            // 数据没变不代表画面没变：换了画、装了新包、或者上一次渲染的图是旧槽位
            // 留下的，都要靠一次 updateAll 覆盖掉。命中裁图缓存时它只是解码一次，很便宜。
            foregroundScope.launch { runCatchingCancellable { ArtworkWidget().updateAll(context) } }
            prewarmIfNeeded(context)
        } else {
            refreshNow(context, userInitiated = foreground)
            refreshInline(context) } }

    /**
     * 安装更新/开机后立刻把桌面重绘一次：系统不会主动刷 widget，宿主会一直保留
     * 上一次的 RemoteViews（图旧、文字也旧），于是"装了新包桌面还是老样子"。
     */
    fun refreshAfterInstall(context: Context) {
        if (!hasWidgets(context)) return
        foregroundScope.launch { runCatchingCancellable { ArtworkWidget().updateAll(context) } }
        refreshNow(context, userInitiated = true)
        refreshInline(context) }
    fun refreshInline(context: Context) {
        if (!hasWidgets(context)) return
        // compareAndSet, not a volatile read-then-write: two onResume callbacks
        // racing here would both pass the guard and run two inline fetches.
        if (!inlineFetching.compareAndSet(false, true)) return
        foregroundScope.launch {
            try {
                val snapshot = resolveTodaySnapshot(context) ?: return@launch
                if (WidgetImageStore.hasSource(context, snapshot.paintingId, snapshot.imageUrl)) {
                    runCatchingCancellable { ArtworkWidget().updateAll(context) }
                    return@launch }
                WidgetImageStore.ensure( context, snapshot.paintingId, snapshot.imageUrl, INLINE_FETCH_BUDGET_MS )
                runCatchingCancellable { ArtworkWidget().updateAll(context) }
                runCatchingCancellable { prewarmNext(context) }
            } finally {
                inlineFetching.set(false) } } }
    fun onTodayPaintingLoaded(context: Context, paintingId: Int, source: Bitmap) {
        if (!hasWidgets(context)) return
        foregroundScope.launch {
            try {
                val snapshot = resolveTodaySnapshot(context) ?: return@launch
                if (snapshot.paintingId != paintingId) return@launch
                if (WidgetImageStore.hasSource(context, paintingId, snapshot.imageUrl)) return@launch
                val record = WidgetImageStore.storeFromApp(context, paintingId, snapshot.imageUrl, source)
                if (record.state == WidgetFetchState.READY) {
                    runCatchingCancellable { ArtworkWidget().updateAll(context) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not hand the painting to the widget", e) } } }
    fun prewarmIfNeeded(context: Context) {
        if (!hasWidgets(context)) return
        val tomorrow = LocalDate.now(context.appClock()).plusDays(1).toEpochDay()
        val id = WidgetSnapshot.prewarmId(context)
        val url = WidgetSnapshot.prewarmUrl(context)
        val warmed = id >= 0 && url.isNotBlank() && widgetPrewarmIsFresh( warmDay = WidgetSnapshot.prewarmDay(context), warmStamp = WidgetSnapshot.prewarmStamp(context), targetDay = tomorrow,
            currentStamp = WidgetSnapshot.currentStamp(context), ) && WidgetImageStore.hasPrewarm(context, id, url)
        if (!warmed) prewarmNow(context) }
    fun prewarmNow(context: Context) {
        if (!hasWidgets(context)) return
        val request = OneTimeWorkRequestBuilder<WidgetPrewarmWorker>().setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(PREWARM_ID, ExistingWorkPolicy.KEEP, request) }
    fun ensureDaily(context: Context) {
        val placed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PLACED, false) || hasWidgets(context)
        if (!placed) {
            cancelDaily(context)
            return }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_PLACED, true) }
        scheduleFlip(context)
        val nightly = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(1, TimeUnit.DAYS).setInitialDelay(millisUntilLocalTime(1, 0, context.appClock()), TimeUnit.MILLISECONDS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY_ID, ExistingPeriodicWorkPolicy.UPDATE, nightly)
        val evening = PeriodicWorkRequestBuilder<WidgetPrewarmWorker>(1, TimeUnit.DAYS).setInitialDelay(millisUntilLocalTime(20, 0, context.appClock()), TimeUnit.MILLISECONDS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(PREWARM_DAILY_ID, ExistingPeriodicWorkPolicy.UPDATE, evening) }
    fun cancelDaily(context: Context) {
        alarmManager(context)?.cancel(flipIntent(context))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(KEY_PLACED) }
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(DAILY_ID)
        wm.cancelUniqueWork(PREWARM_DAILY_ID)
        wm.cancelUniqueWork(PREWARM_ID) }
    fun onFlip(context: Context) {
        scheduleFlip(context)
        refreshNow(context) }
    private fun scheduleFlip(context: Context) {
        val am = alarmManager(context) ?: return
        val clock = context.appClock()
        am.setAndAllowWhileIdle( AlarmManager.RTC_WAKEUP, clock.millis() + millisUntilLocalTime(0, 5, clock), flipIntent(context)
        ) }
    private fun flipIntent(context: Context): PendingIntent = PendingIntent.getBroadcast( context, FLIP_REQUEST, Intent(context, WidgetFlipReceiver::class.java).setAction(ACTION_WIDGET_FLIP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE )
    private fun alarmManager(context: Context): AlarmManager? = context.getSystemService(AlarmManager::class.java)
    private fun millisUntilLocalTime(hour: Int, minute: Int, clock: Clock): Long {
        val now = LocalDateTime.now(clock)
        var next = now.toLocalDate().atTime(LocalTime.of(hour, minute))
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).toMillis() } }
class WidgetFlipReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == WidgetSchedule.ACTION_WIDGET_FLIP) {
            runCatching { WidgetSchedule.onFlip(context) }
                .onFailure { Log.e("WidgetFlipReceiver", "flip failed", it) } } } }
internal suspend fun prewarmNext(context: Context): Boolean {
    val targetDay = LocalDate.now(context.appClock()).plusDays(1).toEpochDay()
    val cachedDay = WidgetSnapshot.prewarmDay(context)
    val cachedId = WidgetSnapshot.prewarmId(context)
    val cachedUrl = WidgetSnapshot.prewarmUrl(context)
    if (cachedId >= 0 && cachedUrl.isNotBlank() && widgetPrewarmIsFresh( warmDay = cachedDay, warmStamp = WidgetSnapshot.prewarmStamp(context), targetDay = targetDay, currentStamp = WidgetSnapshot.currentStamp(context),
        ) && WidgetImageStore.hasPrewarm(context, cachedId, cachedUrl)
    ) {
        return true }
    val snapshot = resolveTomorrowSnapshot(context) ?: return false
    if (!WidgetImageStore.prewarm(context, snapshot.paintingId, snapshot.imageUrl)) return false
    WidgetSnapshot.writePrewarm(context, snapshot)
    return true }

/** 纯 JVM 可测契约：主动触发标志的键名与缺省值读写一致，不依赖 WorkManager 的 Bundle。 */
internal fun encodeUserInitiated(userInitiated: Boolean): Map<String, Boolean> =
    mapOf(WidgetSchedule.KEY_USER_INITIATED to userInitiated)

internal fun decodeUserInitiated(values: Map<String, Boolean>): Boolean =
    values[WidgetSchedule.KEY_USER_INITIATED] ?: false

/** 把主动触发标志写进 WorkManager 入参；生产路径专用，单测走上面的 Map 契约。 */
internal fun refreshWorkData(userInitiated: Boolean): Data =
    Data.Builder().putBoolean(WidgetSchedule.KEY_USER_INITIATED, userInitiated).build()

internal fun extractUserInitiated(input: Data): Boolean =
    input.getBoolean(WidgetSchedule.KEY_USER_INITIATED, false)
class WidgetUpdateWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) {
            if (!WidgetSchedule.hasWidgets(applicationContext)) return@withContext Result.success()
            val snapshot = resolveTodaySnapshot(applicationContext)
            val userInitiated = extractUserInitiated(inputData)
            val ready = snapshot != null &&
                WidgetImageStore.ensure( applicationContext, snapshot.paintingId, snapshot.imageUrl, WidgetImageStore.WORKER_FETCH_BUDGET_MS, requireUnmetered = requireUnmeteredFor(userInitiated) ).state == WidgetFetchState.READY
            ArtworkWidget().updateAll(applicationContext)
            runCatchingCancellable { WidgetSchedule.publishPreviews(applicationContext) }
            runCatchingCancellable { prewarmNext(applicationContext) }
            if (snapshot != null && !ready) {
                WidgetSchedule.refreshSoon(applicationContext, snapshot.paintingId, delaySeconds = 90L) }
            when {
                snapshot != null && ready -> Result.success()
                runAttemptCount >= RETRY_LIMIT -> Result.failure()
                else -> Result.retry() } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "widget refresh failed (attempt $runAttemptCount)", e)
        if (runAttemptCount >= RETRY_LIMIT) Result.failure() else Result.retry() }
    private companion object {
        const val TAG = "WidgetUpdateWorker"
        const val RETRY_LIMIT = 4 } }
class WidgetPrewarmWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) {
            if (!WidgetSchedule.hasWidgets(applicationContext)) return@withContext Result.success()
            if (prewarmNext(applicationContext)) Result.success() else retryOrGiveUp() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "pre-warm failed (attempt $runAttemptCount)", e)
        retryOrGiveUp() }
    private fun retryOrGiveUp(): Result = if (runAttemptCount >= RETRY_LIMIT) Result.failure() else Result.retry()
    private companion object {
        const val TAG = "WidgetPrewarmWorker"
        const val RETRY_LIMIT = 4 } }
