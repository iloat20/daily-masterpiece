package com.dailymasterpiece.app
import android.app.Application
import android.content.ComponentCallbacks2
import android.util.Log
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.bitmapFactoryMaxParallelism
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.memoryCacheMaxSizePercentWhileInBackground
import coil3.size.Precision
import com.dailymasterpiece.app.data.content.ContentRefresh
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.notify.DailyNotifier
import com.dailymasterpiece.app.prewarm.DailyPrewarm
import com.dailymasterpiece.app.widget.WidgetArt
import com.dailymasterpiece.app.widget.WidgetSchedule
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.content.Context
import okio.Path.Companion.toOkioPath
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
class DailyApp : Application(), SingletonImageLoader.Factory {
    /**
     * 全应用的时间轴。生产环境就是系统时钟；快进 365 天的测试替身从这里换掉，
     * 主进程、worker、receiver 与小组件才会读到同一个"今天"。
     */
    val clock: Clock = Clock.systemDefaultZone()
    lateinit var container: AppContainer
        private set
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override fun newImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder().maxSizePercent(context, MEMORY_CACHE_PERCENT)
                    .build() }.memoryCacheMaxSizePercentWhileInBackground(BACKGROUND_MEMORY_CACHE_PERCENT)
            .diskCache {
                DiskCache.Builder().directory(context.cacheDir.resolve(COIL_DISK_DIR).toOkioPath()).maxSizeBytes(COIL_DISK_BYTES)
                    .build() }.bitmapFactoryMaxParallelism(BITMAP_DECODE_PARALLELISM).precision(Precision.INEXACT).build()
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        ) {
            WidgetArt.trimMemory() } }
    override fun onLowMemory() {
        super.onLowMemory()
        WidgetArt.trimMemory() }
    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this, appScope, clock)
        runCatching { ContentRefresh.schedule(this) }
            .onFailure { Log.w(TAG, "content refresh scheduling failed", it) }
        appScope.launch {
            runCatching { ContentRefresh.checkNow(this@DailyApp) }
                .onFailure { Log.w(TAG, "content check failed", it) } }
        observeExhibitionNetwork()
        appScope.launch {
            runCatching { ImageWarm.schedule(this@DailyApp) }
                .onFailure { Log.w(TAG, "failed to queue image warm-up", it) } }
        appScope.launch {
            try {
                SeedImporter.importIfNeeded(this@DailyApp, container.db, container.contentStore)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "seed import failed", e)
            } finally {
                container.seedReady.complete(Unit)
                runCatching { container.exploreRepository.invalidateLocalSearch() }
                    .onFailure { Log.w(TAG, "local search index refresh failed", it) } } }
        appScope.launch {
            combine(container.settings.pushEnabledFlow, container.settings.pushTimeFlow) { enabled, time -> enabled to time }.distinctUntilChanged()
                .catch { Log.e(TAG, "notification settings stream failed", it) }
                .collect { (enabled, time) ->
                    runCatching { DailyNotifier.reschedule(this@DailyApp, enabled, time) }
                        .onFailure { Log.e(TAG, "notification reschedule failed", it) } } }
        appScope.launch {
            runCatching { container.exploreRepository }
                .onFailure { Log.w(TAG, "explore preload failed", it) }
            runCatching { container.collections }
                .onFailure { Log.w(TAG, "collection preload failed", it) } }
        appScope.launch {
            runCatching { WidgetSchedule.refreshIfStale(this@DailyApp) }
                .onFailure { Log.e(TAG, "failed to queue widget refresh", it) }
            runCatching { WidgetSchedule.ensureDaily(this@DailyApp) }
                .onFailure { Log.e(TAG, "failed to schedule the nightly widget refresh", it) }
            runCatching { DailyPrewarm.schedule(this@DailyApp) }
                .onFailure { Log.e(TAG, "failed to schedule the nightly image pre-warm", it) }
            runCatching { DailyPrewarm.prewarmIfStale(this@DailyApp) }
                .onFailure { Log.e(TAG, "failed to queue the image pre-warm", it) } } }
    private fun observeExhibitionNetwork() {
        val cache = container.exhibitionImages
        val daily = container.dailyImages
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (manager == null) return
        val initial = manager.isActiveNetworkMetered
        cache.setMetered(initial)
        daily.setMetered(initial)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                cache.setMetered(metered)
                daily.setMetered(metered) }
            override fun onLost(network: Network) {
                cache.setMetered(true)
                daily.setMetered(true) } }
        runCatching { manager.registerDefaultNetworkCallback(callback) }
            .onFailure { Log.w(TAG, "network callback unavailable; warm-up stays paused", it) } }
    private companion object {
        const val TAG = "DailyApp"
        const val MEMORY_CACHE_PERCENT = 0.20
        const val BACKGROUND_MEMORY_CACHE_PERCENT = 0.10
        const val COIL_DISK_DIR = "coil3_disk_cache"
        const val COIL_DISK_BYTES = 64L * 1024 * 1024
        const val BITMAP_DECODE_PARALLELISM = 3 } }
