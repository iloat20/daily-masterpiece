package com.dailymasterpiece.app.prewarm

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.appClock
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.repo.DailyRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * 把接下来几天的主图提前放进 Coil 磁盘缓存。
 *
 * 详情页的底图请求就是 [CommonsImage.candidates] 的第一项（1080px），这里用同一个
 * URL、同一个尺寸去请求，明天零点翻页时才能命中同一份磁盘缓存。只预热未来几天，
 * 今天那张正常打开时自然会被读。
 */
internal object DailyPrewarm {
    const val DAYS = 4
    private const val PERIODIC_WORK = "daily-prewarm"
    private const val ONE_SHOT_WORK = "daily-prewarm-once"
    private const val PREFS = "daily_prewarm"
    private const val KEY_WARMED_DAY = "warmed_day"

    /** 从 [today] 起的连续 [days] 天（含今天）。纯函数，供测试钉住窗口。 */
    fun plan(today: Long, days: Int = DAYS): List<Long> {
        require(days >= 1) { "days must be at least 1" }
        return (0 until days).map { today + it } }

    /** 每天 20:10 在「不计费网络」上跑一次；与小组件的 20:00 预热错开。 */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<DailyPrewarmWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(millisUntilLocalTime(20, 10, context.appClock()), TimeUnit.MILLISECONDS)
            .setConstraints(unmetered())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request) }

    /** 冷启动时补一次；今天已经成功预热过就直接跳过，避免每次打开都重跑。 */
    fun prewarmIfStale(context: Context) {
        val today = LocalDate.now(context.appClock()).toEpochDay()
        val warmedDay = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_WARMED_DAY, Long.MIN_VALUE)
        if (warmedDay == today) return
        val request = OneTimeWorkRequestBuilder<DailyPrewarmWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(unmetered())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(ONE_SHOT_WORK, ExistingWorkPolicy.KEEP, request) }

    internal fun markWarmed(context: Context, day: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_WARMED_DAY, day)
            .apply() }

    /**
     * 预热今天起 [days] 天的主图，返回成功进入磁盘缓存的张数。
     * 调用方负责保证网络不计费（worker 用 WorkManager 约束；测试不涉及网络）。
     */
    suspend fun warm(
        context: Context,
        repository: DailyRepository,
        days: Int = DAYS,
        width: Int = CommonsImage.SCREEN_WIDTH,
    ): Int = withContext(Dispatchers.IO) {
        val picks = repository.picks(plan(repository.todayEpochDay(), days))
        val loader = SingletonImageLoader.get(context)
        var warmed = 0
        for (pick in picks) {
            val url = CommonsImage.candidates(pick.painting.commonsUrl, width).first()
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(width)
                // 预热的目的是落盘，不是占着内存和用户正在看的图抢缓存。
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build()
            val loaded = try {
                loader.execute(request)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "prewarm failed for day ${pick.epochDay}", e)
                false
            }
            if (loaded) warmed++ }
        warmed }

    private fun unmetered() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.UNMETERED)
        .build()

    private const val TAG = "DailyPrewarm"
}

private fun millisUntilLocalTime(hour: Int, minute: Int, clock: Clock): Long {
    val now = LocalDateTime.now(clock)
    var next = now.toLocalDate().atTime(LocalTime.of(hour, minute))
    if (!next.isAfter(now)) next = next.plusDays(1)
    return Duration.between(now, next).toMillis() }

class DailyPrewarmWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val app = applicationContext as? DailyApp
            ?: return Result.success()
        val today = LocalDate.now(app.clock).toEpochDay()
        val warmed = DailyPrewarm.warm(app, app.container.dailyRepository)
        if (warmed > 0) {
            DailyPrewarm.markWarmed(app, today)
            Result.success()
        } else {
            retryOrGiveUp() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "prewarm failed (attempt $runAttemptCount)", e)
        retryOrGiveUp() }

    private fun retryOrGiveUp(): Result =
        if (runAttemptCount >= RETRY_LIMIT) Result.failure() else Result.retry()

    private companion object {
        const val TAG = "DailyPrewarmWorker"
        const val RETRY_LIMIT = 3 }
}
