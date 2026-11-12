package com.dailymasterpiece.app

import android.app.Application
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.notify.DailyNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class DailyApp : Application() {
    lateinit var container: AppContainer
        private set
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            SeedImporter.importIfNeeded(this@DailyApp, container.db)
            combine(container.settings.pushEnabledFlow, container.settings.pushTimeFlow) { enabled, time -> enabled to time }
                .collect { (enabled, time) -> DailyNotifier.reschedule(this@DailyApp, enabled, time) }
        }
    }
}
