package com.dailymasterpiece.app.notify

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.RoomHistorySource
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import com.dailymasterpiece.app.widget.WidgetSchedule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class NotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.IO) {
            // WorkManager can start the process without any Activity state and
            // applicationContext is not guaranteed to be DailyApp (tests,
            // multi-process setups). Build the repository locally instead of
            // casting the Application and depending on an in-memory seed gate.
            val db = AppDatabase.get(applicationContext)
            SeedImporter.importIfNeeded(applicationContext, db)
            val repo = DailyRepository(
                RoomPaintingSource(db.paintingDao()),
                RoomPoemSource(db.poemDao()),
                RoomHistorySource(db.historyDao()),
                CompletableDeferred<Unit>(Unit)
            )
            if (!repo.hasData()) {
                Log.w(TAG, "seed data unavailable; skipping today's notification")
            } else {
                val pick = repo.pickFor(repo.todayEpochDay())
                DailyNotifier.show(applicationContext, pick.painting.title, pick.poem.line)
            }
            // The push is the moment the reader looks at the panel. Reconcile
            // the widget here too: if the midnight alarm was lost or its fetch
            // failed, the painting still changes when the notification arrives.
            runCatching { WidgetSchedule.refreshNow(applicationContext) }
                .onFailure { Log.w(TAG, "widget reconcile after the push failed", it) }
        }
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "daily notification failed (attempt $runAttemptCount)", e)
        if (runAttemptCount >= 3) Result.failure() else Result.retry()
    }

    private companion object {
        const val TAG = "NotificationWorker"
    }
}
