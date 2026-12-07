package com.dailymasterpiece.app.notify
import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dailymasterpiece.app.appClock
import com.dailymasterpiece.app.runCatchingCancellable
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.RoomHistorySource
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import com.dailymasterpiece.app.data.repo.SettingsRepository
import com.dailymasterpiece.app.widget.WidgetSchedule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
class NotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) {
            val db = AppDatabase.get(applicationContext)
            SeedImporter.importIfNeeded(applicationContext, db)
            val repo = DailyRepository( RoomPaintingSource(db.paintingDao()), RoomPoemSource(db.poemDao()), RoomHistorySource(db.historyDao()), CompletableDeferred<Unit>(Unit), clock = applicationContext.appClock() )
            val pushEnabled = SettingsRepository(applicationContext).pushEnabledFlow.first()
            if (!pushEnabled) {
                Log.i(TAG, "push is disabled; dropping today's queued notification")
            } else if (!repo.hasData()) {
                Log.w(TAG, "seed data unavailable; skipping today's notification")
            } else {
                val pick = repo.pickFor(repo.todayEpochDay())
                DailyNotifier.show(applicationContext, pick.painting.id, pick.painting.title, pick.poem.line) }
            runCatchingCancellable { WidgetSchedule.refreshNow(applicationContext) }
                .onFailure { Log.w(TAG, "widget reconcile after the push failed", it) } }
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "daily notification failed (attempt $runAttemptCount)", e)
        if (runAttemptCount >= 3) Result.failure() else Result.retry() }
    private companion object {
        const val TAG = "NotificationWorker" } }
