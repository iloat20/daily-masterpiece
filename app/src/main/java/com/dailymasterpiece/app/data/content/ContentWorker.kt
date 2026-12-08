package com.dailymasterpiece.app.data.content
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dailymasterpiece.app.DailyApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
/**
 * Once a week the app looks for a newer year. The worker never blocks the UI:
 * a refresh only swaps the JSON the repositories read on their next load, and
 * the previous bundle stays valid until the new one verifies.
 */
class ContentWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? DailyApp ?: return Result.success()
        return runCatching {
            val installed = app.container.contentUpdater.check(force = true)
            if (installed) {
                // A new year arrived: reseed the calendar, then drop the caches that
                // still hold the old one. Both happen off the main thread.
                val container = app.container
                com.dailymasterpiece.app.data.db.SeedImporter.invalidate()
                com.dailymasterpiece.app.data.db.SeedImporter.importIfNeeded(app, container.db, container.contentStore)
                container.onContentUpdated()
                container.seedReady.complete(Unit)
                runCatching { container.exploreRepository.invalidateLocalSearch() }
            }
        }.fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })
    }
}
internal object ContentRefresh {
    private const val PERIODIC = "content_monthly"
    private const val ONCE = "content_now"
    /** Weekly, so a phone that was off on the first of the month still catches up. */
    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<ContentWorker>(7, TimeUnit.DAYS)
            .setConstraints(constraints)
            .build()
        runCatching {
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
    /** First launch after an update, or when the last check is old. */
    suspend fun checkNow(context: Context) {
        val app = context as? DailyApp ?: return
        val store = app.container.contentStore
        if (System.currentTimeMillis() - store.lastCheck() < TimeUnit.HOURS.toMillis(20)) return
        withContext(Dispatchers.IO) {
            runCatching {
                WorkManager.getInstance(context)
                    .enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ContentWorker>().build())
            }
        }
    }
}
