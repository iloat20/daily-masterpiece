package com.dailymasterpiece.app

import android.content.Context
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.download.MediaStoreSaver
import com.dailymasterpiece.app.data.net.DpmModule
import com.dailymasterpiece.app.data.net.GettyModule
import com.dailymasterpiece.app.data.net.LuxModule
import com.dailymasterpiece.app.data.net.MetModule
import com.dailymasterpiece.app.data.net.MiaModule
import com.dailymasterpiece.app.data.net.NetModule
import com.dailymasterpiece.app.data.net.RijksModule
import com.dailymasterpiece.app.data.net.SmkModule
import com.dailymasterpiece.app.data.net.SmithsonianModule
import com.dailymasterpiece.app.data.net.TretyakovModule
import com.dailymasterpiece.app.data.net.VaModule
import com.dailymasterpiece.app.data.repo.ArtworkRepository
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.Downloader
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.FlowQualitySource
import com.dailymasterpiece.app.data.repo.CollectionIndex
import com.dailymasterpiece.app.data.repo.MetMirror
import com.dailymasterpiece.app.data.repo.NgaIndex
import com.dailymasterpiece.app.data.repo.RoomHistorySource
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import com.dailymasterpiece.app.data.repo.SettingsRepository
import android.app.Application
import kotlinx.coroutines.CompletableDeferred

class AppContainer(app: Application) {
    private val applicationContext: Context = app.applicationContext

    val db: AppDatabase by lazy { AppDatabase.get(applicationContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(applicationContext) }

    val paintingSource by lazy { RoomPaintingSource(db.paintingDao()) }
    val poemSource by lazy { RoomPoemSource(db.poemDao()) }
    val historySource by lazy { RoomHistorySource(db.historyDao()) }

    val seedReady = CompletableDeferred<Unit>()
    val dailyRepository: DailyRepository by lazy { DailyRepository(paintingSource, poemSource, historySource, seedReady) }
    val artworkRepository: ArtworkRepository by lazy {
        ArtworkRepository(paintingSource, FlowQualitySource(settings), MediaStoreSaver(applicationContext))
    }
    val exploreRepository: ExploreRepository by lazy {
        ExploreRepository(
            NetModule.clevelandApi,
            db.exploreDao(),
            MetModule.api,
            MetMirror.fromAssets(applicationContext),
            VaModule.api,
            RijksModule.api,
            GettyModule.api,
            SmkModule.api,
            DpmModule.api,
            NgaIndex.fromAssets(applicationContext),
            SmithsonianModule.api,
            MiaModule.api,
            TretyakovModule.api,
            LuxModule.api
        )
    }
    val collections: CollectionIndex by lazy { CollectionIndex.fromAssets(applicationContext) }
    val mediaStoreDownloader: Downloader by lazy { MediaStoreSaver(applicationContext) }
}
