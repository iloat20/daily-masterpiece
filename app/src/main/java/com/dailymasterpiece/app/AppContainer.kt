package com.dailymasterpiece.app

import android.content.Context
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.download.MediaStoreSaver
import com.dailymasterpiece.app.data.net.NetModule
import com.dailymasterpiece.app.data.repo.ArtworkRepository
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.Downloader
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.FlowQualitySource
import com.dailymasterpiece.app.data.repo.RoomHistorySource
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import com.dailymasterpiece.app.data.repo.SettingsRepository
import android.app.Application

class AppContainer(app: Application) {
    private val applicationContext: Context = app.applicationContext

    val db: AppDatabase by lazy { AppDatabase.get(applicationContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(applicationContext) }

    val paintingSource by lazy { RoomPaintingSource(db.paintingDao()) }
    val poemSource by lazy { RoomPoemSource(db.poemDao()) }
    val historySource by lazy { RoomHistorySource(db.historyDao()) }

    val dailyRepository: DailyRepository by lazy { DailyRepository(paintingSource, poemSource, historySource) }
    val artworkRepository: ArtworkRepository by lazy {
        ArtworkRepository(paintingSource, FlowQualitySource(settings), MediaStoreSaver(applicationContext))
    }
    val exploreRepository: ExploreRepository by lazy {
        ExploreRepository(NetModule.clevelandApi, db.exploreDao())
    }
    val mediaStoreDownloader: Downloader by lazy { MediaStoreSaver(applicationContext) }
}
