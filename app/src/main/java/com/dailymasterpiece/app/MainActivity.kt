package com.dailymasterpiece.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.data.repo.SettingsRepository
import com.dailymasterpiece.app.ui.nav.AppNav
import com.dailymasterpiece.app.ui.theme.AppTheme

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
        requestNotificationPermissionIfNeeded()
        if (intent?.data != null) jumpToToday.intValue++
        setContent {
            val settings = remember { SettingsRepository(applicationContext) }
            val theme by settings.themeFlow.collectAsState(initial = AppTheme.NOCTURNE)
            AppTheme(theme) { AppNav(jumpToToday = jumpToToday.intValue) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.data != null) jumpToToday.intValue++
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
