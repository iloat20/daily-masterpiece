package com.dailymasterpiece.app.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.RoomHistorySource
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource

class NotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val db = AppDatabase.get(applicationContext)
        val repo = DailyRepository(
            RoomPaintingSource(db.paintingDao()),
            RoomPoemSource(db.poemDao()),
            RoomHistorySource(db.historyDao())
        )
        if (!repo.hasData()) return Result.success()
        val pick = repo.pickFor(repo.todayEpochDay())
        DailyNotifier.show(applicationContext, pick.painting.title, pick.poem.line)
        return Result.success()
    }
}
