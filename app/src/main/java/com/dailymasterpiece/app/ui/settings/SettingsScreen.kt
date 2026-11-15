package com.dailymasterpiece.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailymasterpiece.app.BuildConfig
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.data.repo.Quality
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.ui.common.SectionHeader
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.Archive
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.theme.Mineral
import com.dailymasterpiece.app.ui.theme.Nocturne
import com.dailymasterpiece.app.ui.vmFactory
import kotlin.math.roundToInt

private data class ThemeOption(val theme: AppTheme, val name: String, val desc: String, val wall: Color, val accent: Color)
private val THEME_OPTIONS = listOf(
    ThemeOption(AppTheme.NOCTURNE, "墨色展厅", "夜访美术馆", Nocturne.wall, Nocturne.accent),
    ThemeOption(AppTheme.ARCHIVE, "纸本档案", "东方图录", Archive.wall, Archive.accent),
    ThemeOption(AppTheme.MINERAL, "青绿山水", "千里江山", Mineral.wall, Mineral.accent)
)
private val TIMES = listOf("07:00", "08:00", "09:00", "20:00")
private val QUALITIES = listOf(Quality.ORIGINAL to "原图（最高清）", Quality.LARGE to "高清（约2000px）", Quality.SMALL to "省流（约800px）")

@Composable
fun SettingsScreen(onOpenLegal: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as DailyApp).container
    val vm: SettingsViewModel = viewModel(factory = vmFactory { SettingsViewModel(container.settings) })
    val theme by vm.theme.collectAsStateWithLifecycle()
    val push by vm.pushEnabled.collectAsStateWithLifecycle()
    val time by vm.pushTime.collectAsStateWithLifecycle()
    val quality by vm.quality.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current

    var notificationPermissionGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationPermissionGranted = granted }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationPermissionGranted =
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        Text("设置", color = c.ink, fontSize = 25.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
        Text("PREFERENCES", color = c.muted, fontSize = 8.sp, letterSpacing = 2.5.sp)
        Spacer(Modifier.height(10.dp))

        SectionHeader("每日推送", "本地通知 · 无需联网")
        Panel {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("每日名画 + 诗句", color = c.ink, fontSize = 13.sp)
                    Text("每天一封来自馆藏的信", color = c.muted, fontSize = 10.sp)
                }
                Switch(
                    checked = push,
                    onCheckedChange = { enabled ->
                        vm.setPushEnabled(enabled)
                        if (enabled && !notificationPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent)
                )
            }
            if (push && !notificationPermissionGranted) {
                Text(
                    "通知权限未开启，系统不会显示推送。请在系统设置中开启后重试。",
                    color = c.seal, fontSize = 10.sp, modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            if (push) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.matte.copy(alpha = 0.2f)))
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("推送时间", color = c.ink, fontSize = 13.sp)
                    Selector(current = time, options = TIMES.map { it to it }, onSelect = vm::setPushTime)
                }
            }
        }

        SectionHeader("馆藏主题", "三套配色 · 即时换肤")
        Panel {
            THEME_OPTIONS.forEachIndexed { i, opt ->
                val on = opt.theme == theme
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (on) c.accent.copy(alpha = 0.10f) else Color.Transparent)
                        .border(
                            1.dp, if (on) c.accent else Color.Transparent, RoundedCornerShape(10.dp)
                        )
                        .clickable { vm.setTheme(opt.theme) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(8.dp))
                            .background(opt.wall)
                            .border(1.5.dp, opt.accent, RoundedCornerShape(8.dp))
                    ) {
                        Box(
                            Modifier.padding(6.dp).fillMaxSize()
                                .clip(RoundedCornerShape(3.dp)).background(opt.accent.copy(alpha = 0.55f))
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(opt.name, color = c.ink, fontSize = 13.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                        Text(opt.desc, color = c.muted, fontSize = 10.sp)
                    }
                    if (on) Text("✓", color = c.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                if (i != THEME_OPTIONS.lastIndex) Spacer(Modifier.height(6.dp))
            }
        }

        SectionHeader("下载", "画质越高，文件越大")
        Panel {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("默认画质", color = c.ink, fontSize = 13.sp)
                Selector(
                    current = QUALITIES.first { it.first == quality }.second,
                    options = QUALITIES.map { it.first.name to it.second },
                    onSelect = { name -> vm.setQuality(Quality.valueOf(name)) }
                )
            }
        }

        val cacheStatus by container.exhibitionImages.status.collectAsStateWithLifecycle()
        val exhibitionWorks = remember { container.collections.all.sumOf { it.works.size } }
        val budgetMb = (exhibitionWorks * ExhibitionImageCache.AVG_CACHE_KB / 1024f).roundToInt()
        SectionHeader("特展图片", "Wi-Fi 下自动缓存 · 移动数据暂停")
        Panel {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text(
                    when {
                        cacheStatus.paused -> "已暂停 · 等待 Wi-Fi（${cacheStatus.cached}/${cacheStatus.total} 张）"
                        cacheStatus.pending > 0 -> "正在缓存 · ${cacheStatus.cached}/${cacheStatus.total} 张"
                        else -> "全部就绪 · ${cacheStatus.cached} 张"
                    },
                    color = c.ink, fontSize = 13.sp
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    "仅缓存 ${ExhibitionImageCache.CACHE_WIDTH}px 展墙图（整套约 $budgetMb MB），" +
                        "移动数据下不消耗流量，连接 Wi-Fi 后自动续传。",
                    color = c.muted, fontSize = 10.sp, lineHeight = 15.sp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "高清大图在查看详情或下载时按需联网，不占用缓存空间。",
                    color = c.muted, fontSize = 10.sp
                )
            }
        }

        SectionHeader("关于", "开放馆藏 · 公共领域")
        Panel {
            val datasetSize by produceState(initialValue = 0) {
                value = runCatching { container.db.paintingDao().count() }.getOrDefault(0)
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text("每日名画 v${BuildConfig.VERSION_NAME}", color = c.ink, fontSize = 14.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("收录 $datasetSize 幅名画 · $datasetSize 句诗词", color = c.muted, fontSize = 10.sp)
                Text("来源：多家开放馆藏 · 公共领域 CC0 / Open Access", color = c.muted, fontSize = 10.sp)
                // The explore wings span more museums than the daily rotation;
                // NGA is bundled as a local index because it has no query API.
                Text("探索：跨馆检索 · 含故宫与华盛顿国家美术馆 2,916 幅公版绘画", color = c.muted, fontSize = 10.sp)
                Text("特展：12 个主题展 · $exhibitionWorks 幅 · 预览仅在 Wi-Fi 下缓存", color = c.muted, fontSize = 10.sp)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.matte.copy(alpha = 0.2f)))
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onOpenLegal).padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("许可 · 归因 · 隐私", color = c.ink, fontSize = 13.sp)
                        Text("MIT 代码许可 · 逐馆来源 · 不收集个人信息", color = c.muted, fontSize = 10.sp)
                    }
                    Text("›", color = c.accent, fontSize = 18.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalThemeColors.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(1.dp, c.matte.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) { content() }
}

@Composable
private fun Selector(current: String, options: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val c = LocalThemeColors.current
    Box {
        TextButton(onClick = { expanded = true }) {
            Text("$current ▾", color = c.accent, fontSize = 12.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, fontSize = 12.sp, color = c.ink) },
                    onClick = { expanded = false; onSelect(value) }
                )
            }
        }
    }
}
