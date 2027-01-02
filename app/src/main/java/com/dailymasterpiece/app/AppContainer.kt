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
import com.dailymasterpiece.app.data.content.ContentStore
import com.dailymasterpiece.app.data.content.ContentUpdater
import com.dailymasterpiece.app.data.db.SeedImporter
import java.util.concurrent.atomic.AtomicReference
import com.dailymasterpiece.app.data.repo.CollectionIndex
import com.dailymasterpiece.app.data.repo.MetMirror
import com.dailymasterpiece.app.data.repo.NgaIndex
import com.dailymasterpiece.app.data.repo.NationalmuseumIndex
import com.dailymasterpiece.app.data.repo.LouvreIndex
import com.dailymasterpiece.app.data.repo.NationalGalleryIndex
import com.dailymasterpiece.app.data.repo.PushkinIndex
import com.dailymasterpiece.app.data.repo.WhitneyIndex
import com.dailymasterpiece.app.data.repo.CapodimonteIndex
import com.dailymasterpiece.app.data.repo.WgaIndex
import com.dailymasterpiece.app.data.repo.PinakothekIndex
import com.dailymasterpiece.app.data.repo.RoomHistorySource
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import com.dailymasterpiece.app.data.repo.SettingsRepository
import com.dailymasterpiece.app.data.repo.StaedelIndex
import com.dailymasterpiece.app.data.repo.YaleIndex
import android.app.Application
import com.dailymasterpiece.app.data.img.BundledCovers
import com.dailymasterpiece.app.data.img.DailyImageCache
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.data.cache.ImageCacheStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import java.time.Clock
class AppContainer(app: Application, val appScope: CoroutineScope, val clock: Clock = Clock.systemDefaultZone()) {
    private val applicationContext: Context = app.applicationContext
    val db: AppDatabase by lazy { AppDatabase.get(applicationContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(applicationContext) }
    val paintingSource by lazy { RoomPaintingSource(db.paintingDao()) }
    val poemSource by lazy { RoomPoemSource(db.poemDao()) }
    val historySource by lazy { RoomHistorySource(db.historyDao()) }
    val seedReady = CompletableDeferred<Unit>()
    val dailyRepository: DailyRepository by lazy { DailyRepository(paintingSource, poemSource, historySource, seedReady, clock = clock) }
    val favorites: FavoritesRepository by lazy { FavoritesRepository(paintingSource, db.favoriteDao(), clock = clock) }
    private val mediaStoreSaver: MediaStoreSaver by lazy { MediaStoreSaver(applicationContext) }
    val artworkRepository: ArtworkRepository by lazy {
        ArtworkRepository(paintingSource, FlowQualitySource(settings), mediaStoreSaver) }
    val exploreRepository: ExploreRepository by lazy {
        ExploreRepository(
            api = NetModule.clevelandApi,
            dao = db.exploreDao(),
            metApi = MetModule.api,
            metMirror = MetMirror.fromAssets(applicationContext),
            vaApi = VaModule.api,
            rijksApi = RijksModule.api,
            gettyApi = GettyModule.api,
            smkApi = SmkModule.api,
            dpmApi = DpmModule.api,
            ngaIndex = NgaIndex.fromAssets(applicationContext),
            siApi = SmithsonianModule.api,
            siEnabled = SmithsonianModule.isConfigured,
            miaApi = MiaModule.api,
            tretyakovApi = TretyakovModule.api,
            luxApi = LuxModule.api,
            nationalmuseumIndex = NationalmuseumIndex.fromAssets(applicationContext),
            famousIndex = FamousIndex.fromAssets(applicationContext),
            collections = collections,
            paintings = paintingSource,
            seedReady = seedReady,
            yaleIndex = YaleIndex.fromAssets(applicationContext),
            staedelIndex = StaedelIndex.fromAssets(applicationContext),
            pushkinIndex = PushkinIndex.fromAssets(applicationContext),
            louvreIndex = LouvreIndex.fromAssets(applicationContext),
            nationalGalleryIndex = NationalGalleryIndex.fromAssets(applicationContext),
            whitneyIndex = WhitneyIndex.fromAssets(applicationContext),
            pinakothekIndex = PinakothekIndex.fromAssets(applicationContext),
            capodimonteIndex = CapodimonteIndex.fromAssets(applicationContext),
            wgaIndex = WgaIndex.fromAssets(applicationContext),
            clock = clock
        ) }
    val contentStore by lazy { ContentStore(applicationContext) }
    val contentUpdater by lazy {
        ContentUpdater(
            contentStore,
            BuildConfig.CONTENT_MANIFEST_URLS.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        )
    }
    private val collectionsRef = AtomicReference<CollectionIndex?>(null)
    val collections: CollectionIndex
        get() = collectionsRef.get() ?: CollectionIndex.load(applicationContext, contentStore).also { collectionsRef.set(it) }
    /** After a year is swapped in: drop the in-memory indexes so the next read re-imports. */
    fun onContentUpdated() {
        collectionsRef.set(null)
        SeedImporter.invalidate()
        dailyRepository.invalidateCache()
    }
    val dailyImages: DailyImageCache by lazy {
        DailyImageCache( directory = DailyImageCache.directory(applicationContext), client = NetModule.shared, scope = appScope
        ) }
    val exhibitionImages: ExhibitionImageCache by lazy {
        ExhibitionImageCache(
            directory = java.io.File(applicationContext.cacheDir, "exhibitions/v${ExhibitionImageCache.CACHE_VERSION}"), client = NetModule.shared, scope = appScope, covers = BundledCovers.fromAssets(applicationContext),
            clock = clock
        ) }
    val imageCacheStore: ImageCacheStore by lazy { ImageCacheStore(applicationContext, exhibitionImages) }
    val siConfigured: Boolean get() = SmithsonianModule.isConfigured
    val mediaStoreDownloader: Downloader by lazy { mediaStoreSaver }
    val cardSaver: CardSaver by lazy { mediaStoreSaver }
    val shareComposer: com.dailymasterpiece.app.ui.detail.ShareComposer by lazy {
        com.dailymasterpiece.app.ui.detail.ShareComposer(applicationContext, NetModule.shared, clock) } }
