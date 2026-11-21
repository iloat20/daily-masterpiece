package com.dailymasterpiece.app

import android.app.Application
import android.util.Log
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.notify.DailyNotifier
import com.dailymasterpiece.app.widget.WidgetSchedule
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class DailyApp : Application() {
    lateinit var container: AppContainer
        private set
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (manager == null) return // cache starts metered; stay paused
        cache.setMetered(manager.isActiveNetworkMetered)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                // A Wi-Fi hotspot can itself be metered; trust the platform
                // flag rather than guessing from the transport type.
                cache.setMetered(!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
            }

            override fun onLost(network: Network) {
                cache.setMetered(true)
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback) }
            .onFailure { Log.w(TAG, "network callback unavailable; warm-up stays paused", it) }
    }

    private companion object {
        const val TAG = "DailyApp"
    }
}
