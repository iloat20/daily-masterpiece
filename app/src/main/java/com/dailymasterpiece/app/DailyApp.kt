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
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.notify.DailyNotifier
import com.dailymasterpiece.app.widget.WidgetArt
import com.dailymasterpiece.app.widget.WidgetSchedule
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.content.Context
import java.time.LocalDate
import okio.Path.Companion.toOkioPath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class DailyApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * The app's only Coil loader.
     *
     * The default 25% heap memory cache is too generous here: a painting screen
     * can hold a 960px wall frame, a 1080px base tier and a 2048px sharp tier
     * at once, and the grid behind it is still decoding tiles. 20% foreground
     * / 10% background leaves room for those bitmaps instead of letting the
     * cache compete with them. Coil already reacts to `onTrimMemory`; this cap
     * just makes the ceiling predictable.
     *
     * `Precision.INEXACT` stops a small museum rendition being upscaled to the
     * requested layout size. Several hosts answer 640–960px files for every
     * width, so an exact 2048px request could otherwise allocate four times the
     * pixels the source actually contains.
     *
     * Three BitmapFactory workers bound the peak of a fast grid scroll: without
     * a cap Coil starts one decode per visible item at once. The disk cache is
     * capped because the daily and exhibition caches already own the offline
     * copies; Coil's cache is only for thumbnails and network fallbacks.
     */
    override fun newImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, MEMORY_CACHE_PERCENT)
                    .build()
            }
            .memoryCacheMaxSizePercentWhileInBackground(BACKGROUND_MEMORY_CACHE_PERCENT)
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve(COIL_DISK_DIR).toOkioPath())
                    .maxSizeBytes(COIL_DISK_BYTES)
                    .build()
            }
            .bitmapFactoryMaxParallelism(BITMAP_DECODE_PARALLELISM)
            .precision(Precision.INEXACT)
            .build()

    /**
     * Coil halves its own cache at `TRIM_MEMORY_RUNNING_LOW`, but the widget
     * keeps a small cache of baked wall bitmaps outside Coil. Drop those when
     * the UI hides or the process reports running-low pressure: the launcher can
     * rebake a wall from the source file, and a low-memory kill of the host
     * process would lose the widget for longer.
     */
    @Suppress("DEPRECATION") // The numeric levels are still delivered; only the constants were deprecated.
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        ) {
            WidgetArt.trimMemory()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        WidgetArt.trimMemory()
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this, appScope)
        // Put the exhibitions on the wall before the reader arrives. The plan
        // always covers the whole year; the cache itself decides whether to
        // run it (Wi-Fi only) or hold it until an unmetered network appears.
        appScope.launch {
            runCatching {
                val plan = ExhibitionImageCache.plan(
                    container.collections.all,
                    LocalDate.now().monthValue
                )
                container.exhibitionImages.warm(plan.priority, plan.rest)
            }.onFailure { Log.w(TAG, "exhibition warm-up skipped", it) }
        }
        observeExhibitionNetwork()
        appScope.launch {
            try {
                SeedImporter.importIfNeeded(this@DailyApp, container.db)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "seed import failed", e)
            } finally {
                // Signals "import finished" (success or failure). hasData()
                // checks the real tables, so a failed import degrades to an
                // empty state instead of hanging every await() forever.
                container.seedReady.complete(Unit)
            }
        }
        // Put the daily paintings on disk too: a phone that loses signal
        // should still open today's wall, and revisiting a day must not hit
        // the museum CDN again. Today / yesterday / tomorrow go first, then
        // the remaining year; [DailyImageCache] itself waits for Wi-Fi.
        appScope.launch {
            container.seedReady.await()
            runCatching {
                val today = container.dailyRepository.todayEpochDay()
                val priority = listOf(today, today - 1, today + 1).mapNotNull { day ->
                    runCatching {
                        container.dailyRepository.pickFor(day).painting.commonsUrl
                    }.getOrNull()
                }
                val all = container.dailyRepository.allImageUrls()
                container.dailyImages.warm(priority, all)
            }.onFailure { Log.w(TAG, "daily image warm-up skipped", it) }
        }
        appScope.launch {
            combine(container.settings.pushEnabledFlow, container.settings.pushTimeFlow) { enabled, time -> enabled to time }
                // Any DataStore write re-emits both flows; only a real change
                // should rebuild the periodic work request.
                .distinctUntilChanged()
                .catch { Log.e(TAG, "notification settings stream failed", it) }
                .collect { (enabled, time) ->
                    // Without this boundary a WorkManager/IO exception would
                    // cancel the collector for good: later setting changes
                    // would silently stop rescheduling notifications.
                    runCatching { DailyNotifier.reschedule(this@DailyApp, enabled, time) }
                        .onFailure { Log.e(TAG, "notification reschedule failed", it) }
                }
        }
        // Paintings are ready: reconcile the home-screen widget with today's
        // pick. The call no-ops when the panel already holds today's painting,
        // so a cold start does not re-render it for nothing.
        runCatching { WidgetSchedule.refreshIfStale(this@DailyApp) }
            .onFailure { Log.e(TAG, "failed to queue widget refresh", it) }
        runCatching { WidgetSchedule.ensureDaily(this@DailyApp) }
            .onFailure { Log.e(TAG, "failed to schedule the nightly widget refresh", it) }
    }

    /**
     * Wi-Fi only. A metered link — or an unknown network — pauses the
     * exhibition warm-up; the remembered plan resumes as soon as an
     * unmetered network appears, with no user action required.
     */
    private fun observeExhibitionNetwork() {
        val cache = container.exhibitionImages
        val daily = container.dailyImages
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (manager == null) return // caches start metered; stay paused
        val initial = manager.isActiveNetworkMetered
        cache.setMetered(initial)
        daily.setMetered(initial)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                // A Wi-Fi hotspot can itself be metered; trust the platform
                // flag rather than guessing from the transport type.
                val metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                cache.setMetered(metered)
                daily.setMetered(metered)
            }

            override fun onLost(network: Network) {
                cache.setMetered(true)
                daily.setMetered(true)
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback) }
            .onFailure { Log.w(TAG, "network callback unavailable; warm-up stays paused", it) }
    }

    private companion object {
        const val TAG = "DailyApp"
        /** Foreground share of the heap; Coil's default is 25%. */
        const val MEMORY_CACHE_PERCENT = 0.20
        /** Background cache is deliberately smaller: quick restore, no overnight pin. */
        const val BACKGROUND_MEMORY_CACHE_PERCENT = 0.10
        /** Coil disk cache is an L2 for thumbnails, not a second offline archive. */
        const val COIL_DISK_DIR = "coil3_disk_cache"
        const val COIL_DISK_BYTES = 64L * 1024 * 1024
        /** Bound simultaneous BitmapFactory decodes during a fast grid scroll. */
        const val BITMAP_DECODE_PARALLELISM = 3
    }
}
