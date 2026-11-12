package com.dailymasterpiece.app

import android.app.Application
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.RoomHistorySource
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import com.dailymasterpiece.app.data.repo.SettingsRepository

class AppContainer(app: Application) {
    private val applicationContext = app.applicationContext
    val db: AppDatabase by lazy { AppDatabase.get(applicationContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(applicationContext) }
    val dailyRepository: DailyRepository by lazy {
        DailyRepository(
            RoomPaintingSource(db.paintingDao()),
            RoomPoemSource(db.poemDao()),
            RoomHistorySource(db.historyDao())
        )
    }
}
