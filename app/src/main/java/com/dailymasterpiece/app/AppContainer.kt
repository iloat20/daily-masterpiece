package com.dailymasterpiece.app

import android.content.Context
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.download.CardSaver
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
import com.dailymasterpiece.app.data.repo.FamousIndex
import com.dailymasterpiece.app.data.repo.FavoritesRepository
import com.dailymasterpiece.app.data.repo.FlowQualitySource
import com.dailymasterpiece.app.data.repo.CollectionIndex
import com.dailymasterpiece.app.data.repo.MetMirror
import com.dailymasterpiece.app.data.repo.NgaIndex
import com.dailymasterpiece.app.data.repo.NationalmuseumIndex
import com.dailymasterpiece.app.data.repo.RoomHistorySource
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import com.dailymasterpiece.app.data.repo.SettingsRepository
import android.app.Application
import com.dailymasterpiece.app.data.img.BundledCovers
import com.dailymasterpiece.app.data.img.DailyImageCache
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope

class AppContainer(app: Application, val appScope: CoroutineScope) {
    private val applicationContext: Context = app.applicationContext

    val db: AppDatabase by lazy { AppDatabase.get(applicationContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(applicationContext) }

    val paintingSource by lazy { RoomPaintingSource(db.paintingDao()) }
    val poemSource by lazy { RoomPoemSource(db.poemDao()) }
    val historySource by lazy { RoomHistorySource(db.historyDao()) }

    val seedReady = CompletableDeferred<Unit>()
    val dailyRepository: DailyRepository by lazy { DailyRepository(paintingSource, poemSource, historySource, seedReady) }
    val favorites: FavoritesRepository by lazy { FavoritesRepository(paintingSource, db.favoriteDao()) }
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
            LuxModule.api,
            NationalmuseumIndex.fromAssets(applicationContext),
            FamousIndex.fromAssets(applicationContext)
        )
    }
    val collections: CollectionIndex by lazy { CollectionIndex.fromAssets(applicationContext) }
    /** The daily wall keeps its own 365-frame cache; see [DailyImageCache]. */
    val dailyImages: DailyImageCache by lazy {
        DailyImageCache(
            directory = DailyImageCache.directory(applicationContext),
            client = NetModule.shared,
            scope = appScope
        )
    }
    /** One shared cache for all twelve hangs; the UI reads local files first. */
    val exhibitionImages: ExhibitionImageCache by lazy {
        ExhibitionImageCache(
            directory = java.io.File(applicationContext.cacheDir, "exhibitions/v${ExhibitionImageCache.CACHE_VERSION}"),
            client = NetModule.shared,
            scope = appScope,
            // 256px covers shipped in the APK: the strip paints on a cold
            // install instead of waiting for the Wi-Fi warm-up.
            covers = BundledCovers.fromAssets(applicationContext)
        )
    }
    /** One saver serves both the artwork download and the share card. */
    private val mediaStoreSaver: MediaStoreSaver by lazy { MediaStoreSaver(applicationContext) }
    val mediaStoreDownloader: Downloader by lazy { mediaStoreSaver }
    val cardSaver: CardSaver by lazy { mediaStoreSaver }
    /** Draws the share card: fetches the photograph, writes the JPEG, builds the intent. */
    val shareComposer: com.dailymasterpiece.app.ui.detail.ShareComposer by lazy {
        com.dailymasterpiece.app.ui.detail.ShareComposer(applicationContext)
    }
}
