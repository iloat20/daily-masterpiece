package com.dailymasterpiece.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.data.repo.SettingsRepository
import com.dailymasterpiece.app.ui.nav.AppNav
import com.dailymasterpiece.app.ui.theme.AppTheme
import com.dailymasterpiece.app.widget.WidgetSchedule

class MainActivity : ComponentActivity() {
    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* granted or denied */ }

    /**
     * The daily notification means "go to today". Navigation 3 keeps no
     * Activity-scoped controller to deep-link into, so the intent becomes a
     * counter the nav graph observes.
     */
    private val jumpToToday = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The launcher owns the screen; let the Scaffold's insets decide where
        // content starts, on every API level, instead of relying on the API 35
        // platform enforcement alone.
        WindowCompat.enableEdgeToEdge(window)
        requestNotificationPermissionIfNeeded()
        if (intent?.data != null) jumpToToday.intValue++
        setContent {
            val settings = remember { SettingsRepository(applicationContext) }
            val theme by settings.themeFlow.collectAsStateWithLifecycle(initialValue = AppTheme.NOCTURNE)
            LaunchedEffect(theme) {
                val controller = WindowCompat.getInsetsController(this@MainActivity.window, this@MainActivity.window.decorView)
                val lightSurface = theme == AppTheme.ARCHIVE
                controller.isAppearanceLightStatusBars = lightSurface
                controller.isAppearanceLightNavigationBars = lightSurface
            }
            AppTheme(theme) { AppNav(jumpToToday = jumpToToday.intValue) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.data != null) jumpToToday.intValue++
    }

    override fun onResume() {
        super.onResume()
        // A warm process never re-runs DailyApp.onCreate, so opening the app
        // has to be the point where a widget left on yesterday's painting gets
        // today's. No-op when the panel is already current.
        runCatching { WidgetSchedule.refreshIfStale(this) }
            .onFailure { android.util.Log.w("MainActivity", "widget day check failed", it) }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return
        // Ask once per install. The old code re-popped the system dialog on
        // every cold start after a denial; the Settings screen still offers an
        // explicit retry for users who change their mind.
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        if (prefs.getBoolean(KEY_PERMISSION_ASKED, false)) return
        prefs.edit().putBoolean(KEY_PERMISSION_ASKED, true).apply()
        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private companion object {
        const val KEY_PERMISSION_ASKED = "notification_permission_asked"
    }
}
