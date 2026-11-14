package com.dailymasterpiece.app

import android.app.Application
import android.util.Log
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.notify.DailyNotifier
import com.dailymasterpiece.app.widget.WidgetSchedule
import android.net.ConnectivityManager
import android.content.Context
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
        // Put the exhibitions on the wall before the reader arrives: this
        // month's whole hang plus every card's cover group, with the rest of
        // the year filled in quietly on an unmetered connection.
        appScope.launch {
            runCatching {
                // Unknown network state is treated as metered: only the covers
                // and this month's hang are fetched on such a link.
                val metered = runCatching {
                    val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    manager?.isActiveNetworkMetered ?: true
                }.getOrDefault(true)
                val plan = ExhibitionImageCache.plan(
                    container.collections.all,
                    java.time.LocalDate.now().monthValue,
                    metered
                )
                container.exhibitionImages.warm(plan.priority, plan.rest)
            }.onFailure { Log.w(TAG, "exhibition warm-up skipped", it) }
        }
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
        // Paintings are ready: refresh the home-screen widget with today's
        // pick (the worker no-ops when nothing changed since the last run).
        runCatching { WidgetSchedule.refreshNow(this@DailyApp) }
            .onFailure { Log.e(TAG, "failed to queue widget refresh", it) }
        runCatching { WidgetSchedule.ensureDaily(this@DailyApp) }
            .onFailure { Log.e(TAG, "failed to schedule the nightly widget refresh", it) }
    }

    private companion object {
        const val TAG = "DailyApp"
    }
}
