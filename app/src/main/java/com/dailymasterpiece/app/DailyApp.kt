package com.dailymasterpiece.app

import android.app.Application
import android.util.Log
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.notify.DailyNotifier
import com.dailymasterpiece.app.widget.WidgetSchedule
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
        container = AppContainer(this)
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
