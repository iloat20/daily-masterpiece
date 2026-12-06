package com.dailymasterpiece.app
import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
class ImageWarmWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val c = (applicationContext as DailyApp).container
        c.seedReady.await()
        val warmDate = LocalDate.now(c.clock)
        val warmDay = warmDate.toEpochDay()
        val plan = ExhibitionImageCache.plan(c.collections.all, warmDate.monthValue)
        val exhibitionWarmed = c.exhibitionImages.warmAndWait(plan.priority, plan.rest)
        val today = c.dailyRepository.todayEpochDay()
        val priority = listOf(today, today - 1, today + 1).mapNotNull { day ->
            runCatchingCancellable { c.dailyRepository.pickFor(day).painting.commonsUrl }.getOrNull() }
        val dailyWarmed = c.dailyImages.warmAndWait(priority, c.dailyRepository.allImageUrls())
        if (exhibitionWarmed && dailyWarmed) ImageWarm.markWarmed(applicationContext, warmDay)
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "bulk image warm failed", e)
        if (runAttemptCount >= 2) Result.failure() else Result.retry() }
    private companion object { const val TAG = "ImageWarmWorker" } }
internal object ImageWarm {
    private const val ID = "image_bulk_warm"
    private const val PREFS = "image_warm"
    private const val KEY_DAY = "day"
    fun schedule(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_DAY, Long.MIN_VALUE) == LocalDate.now(context.appClock()).toEpochDay()) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ID, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<ImageWarmWorker>().setConstraints(constraints).build()
        ) }
    fun markWarmed(context: Context, day: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putLong(KEY_DAY, day) } }
    /** Clearing the wall cache makes today's warm-up worth doing again. */
    fun forgetToday(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { remove(KEY_DAY) } } }
