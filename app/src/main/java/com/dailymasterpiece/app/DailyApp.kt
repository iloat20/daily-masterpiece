package com.dailymasterpiece.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.data.net.RetryInterceptor
import com.dailymasterpiece.app.data.net.UserAgentInterceptor
import com.dailymasterpiece.app.notify.DailyNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class DailyApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient {
                OkHttpClient.Builder()
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .addInterceptor(UserAgentInterceptor())
                    .addInterceptor(RetryInterceptor())
                    .build()
            }
            .crossfade(true)
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(192L * 1024 * 1024)
                    .build()
            }
            .build()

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
