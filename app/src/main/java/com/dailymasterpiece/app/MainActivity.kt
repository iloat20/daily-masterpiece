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
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import com.dailymasterpiece.app.ui.nav.AppNav
import com.dailymasterpiece.app.ui.theme.AppTheme
import com.dailymasterpiece.app.widget.WidgetSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
class MainActivity : ComponentActivity() {
    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {  }
    private val jumpToToday = mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.enableEdgeToEdge(window)
        requestNotificationPermissionIfNeeded()
        if (intent?.data != null) jumpToToday.intValue++
        setContent {
            // 暗厅是唯一的主题：墙面恒为深色，状态栏 / 导航栏图标恒为浅色。
            LaunchedEffect(Unit) {
                val controller = WindowCompat.getInsetsController(this@MainActivity.window, this@MainActivity.window.decorView)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false }
            AppTheme { AppNav(jumpToToday = jumpToToday.intValue) } } }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.data != null) jumpToToday.intValue++ }
    override fun onResume() {
        super.onResume()
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { WidgetSchedule.refreshIfStale(this@MainActivity, foreground = true) }
                .onFailure { android.util.Log.w("MainActivity", "widget day check failed", it) } } }
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED ) return
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        if (prefs.getBoolean(KEY_PERMISSION_ASKED, false)) return
        prefs.edit { putBoolean(KEY_PERMISSION_ASKED, true) }
        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    private companion object {
        const val KEY_PERMISSION_ASKED = "notification_permission_asked" } }
