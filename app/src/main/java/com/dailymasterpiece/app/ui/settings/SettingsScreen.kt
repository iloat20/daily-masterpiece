package com.dailymasterpiece.app.ui.settings
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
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
import com.dailymasterpiece.app.data.repo.Quality
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.runCatchingCancellable
import com.dailymasterpiece.app.ui.common.SectionHeader
import com.dailymasterpiece.app.ui.common.ReadingColumn
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.vmFactory
import java.util.Locale
import kotlin.math.roundToInt
private val TIMES = listOf("07:00", "08:00", "09:00", "20:00")
private val QUALITIES = listOf(Quality.ORIGINAL to "原图（最高清）", Quality.LARGE to "高清（约2000px）", Quality.SMALL to "省流（约800px）")
@Composable
fun SettingsScreen(onOpenLegal: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as DailyApp).container
    val vm: SettingsViewModel = viewModel(factory = vmFactory { SettingsViewModel(container.settings, container.imageCacheStore) })
    val push by vm.pushEnabled.collectAsStateWithLifecycle()
    val time by vm.pushTime.collectAsStateWithLifecycle()
    val quality by vm.quality.collectAsStateWithLifecycle()
    val storage by vm.storage.collectAsStateWithLifecycle()
    val cacheClearing by vm.cacheClearing.collectAsStateWithLifecycle()
    val lastFreed by vm.lastFreed.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current
    var notificationPermissionGranted by remember {
        mutableStateOf( Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult( ActivityResultContracts.RequestPermission()
    ) { granted -> notificationPermissionGranted = granted }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationPermissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                vm.refreshStorage() } }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) } }
    ReadingColumn(Modifier.background(galleryBrush(c.wall, c.surface))) {
        SectionHeader("每日推送", subtitle = "本地通知 · 无需联网")
        Panel {
            Row( Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("每日一画 + 诗句", color = c.ink, style = GalleryType.item)
                    Spacer(Modifier.height(3.dp))
                    Text("每天一封来自馆藏的信", color = c.muted, style = GalleryType.footnote) }
                Switch( checked = push,
                    onCheckedChange = { enabled ->
                        vm.setPushEnabled(enabled)
                        if (enabled && !notificationPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    }, colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent, uncheckedTrackColor = c.matte.copy(alpha = 0.35f))
                ) }
            if (push && !notificationPermissionGranted) {
                Text( "通知权限未开启，系统不会显示推送。请在系统设置中开启后重试。", color = c.sealInk, style = GalleryType.footnote, modifier = Modifier.padding(bottom = 10.dp)
                ) }
            if (push) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.hairline))
                Row( Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("推送时间", color = c.ink, style = GalleryType.item)
                    Selector(current = time, options = TIMES.map { it to it }, onSelect = vm::setPushTime) } } }
        SectionHeader("下载", subtitle = "画质越高，文件越大")
        Panel {
            Row( Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("默认画质", color = c.ink, style = GalleryType.item)
                Selector(
                    current = QUALITIES.first { it.first == quality }.second,
                    options = QUALITIES.map { it.first.name to it.second },
                    onSelect = { name -> vm.setQuality(Quality.valueOf(name)) }
                ) } }
        val cacheStatus by container.exhibitionImages.status.collectAsStateWithLifecycle()
        val exhibitionWorks = remember { container.collections.all.sumOf { it.works.size } }
        val budgetMb = (exhibitionWorks * ExhibitionImageCache.AVG_CACHE_KB / 1024f).roundToInt()
        SectionHeader("特展图片", subtitle = "Wi-Fi 下自动缓存 · 移动数据暂停")
        Panel {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Text(
                    when {
                        cacheStatus.paused -> "已暂停 · 等待 Wi-Fi（${cacheStatus.cached}/${cacheStatus.total} 张）"
                        cacheStatus.pending > 0 -> "正在缓存 · ${cacheStatus.cached}/${cacheStatus.total} 张"
                        else -> "全部就绪 · ${cacheStatus.cached} 张"
                    }, color = c.ink, style = GalleryType.item )
                Spacer(Modifier.height(8.dp))
                Text(
                    "仅缓存 ${ExhibitionImageCache.CACHE_WIDTH}px 展墙图（整套约 $budgetMb MB），" + "移动数据下不消耗流量，连接 Wi-Fi 后自动续传。", color = c.muted, style = GalleryType.footnote, lineHeight = 16.sp )
                Spacer(Modifier.height(4.dp))
                Text( "高清大图在查看详情或下载时按需联网，不占用缓存空间。", color = c.muted, style = GalleryType.footnote
                ) } }
        SectionHeader("存储与缓存", subtitle = "清理可重建图片 · 收藏与离线画作不动")
        Panel {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("可清理图片", color = c.ink, style = GalleryType.item)
                    Text(formatCacheBytes(storage.disposableBytes), color = c.accent, style = GalleryType.numeral) }
                Spacer(Modifier.height(8.dp))
                Text("特展墙图 ${formatCacheBytes(storage.exhibitionBytes)} · 通用图片 ${formatCacheBytes(storage.coilBytes)}", color = c.muted, style = GalleryType.footnote)
                Spacer(Modifier.height(3.dp))
                Text("保留：每日离线 ${formatCacheBytes(storage.dailyBytes)} · 小组件 ${formatCacheBytes(storage.widgetBytes)}", color = c.muted, style = GalleryType.footnote, lineHeight = 16.sp)
                if (lastFreed != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(if (lastFreed == 0L) "没有需要清理的图片缓存" else "上次清理释放 ${formatCacheBytes(lastFreed ?: 0L)}", color = c.muted, style = GalleryType.footnote) }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { showClearCacheDialog = true }, enabled = !cacheClearing, contentPadding = PaddingValues(0.dp)) {
                    Text(if (cacheClearing) "清理中…" else "清理图片缓存 ›", color = if (cacheClearing) c.muted else c.accent, style = GalleryType.action) } } }
        SectionHeader("关于", subtitle = "开放馆藏 · 公共领域")
        Panel {
            val datasetSize by produceState(initialValue = 0) {
                value = runCatchingCancellable { container.db.paintingDao().count() }.getOrDefault(0) }
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Text("每日一画 v${BuildConfig.VERSION_NAME}", color = c.ink, style = GalleryType.title)
                Spacer(Modifier.height(10.dp))
                Text("收录 $datasetSize 幅画 · $datasetSize 句诗词", color = c.muted, style = GalleryType.footnote)
                Spacer(Modifier.height(3.dp))
                Text("来源：多家开放馆藏 · 公共领域 CC0 / Open Access", color = c.muted, style = GalleryType.footnote)
                Spacer(Modifier.height(3.dp))
                Text("探索：跨馆检索 · 含故宫与华盛顿国家美术馆 2,916 幅馆藏图像（NGA 为公版）", color = c.muted, style = GalleryType.footnote)
                Spacer(Modifier.height(3.dp))
                Text("特展：12 个主题展 · $exhibitionWorks 幅 · 预览仅在 Wi-Fi 下缓存", color = c.muted, style = GalleryType.footnote)
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.hairline))
                Row( Modifier.fillMaxWidth().clickable(onClick = onOpenLegal).padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("许可 · 归因 · 隐私", color = c.ink, style = GalleryType.item)
                        Spacer(Modifier.height(3.dp))
                        Text("MIT 代码许可 · 逐馆来源 · 不收集个人信息", color = c.muted, style = GalleryType.footnote) }
                    Text("›", color = c.muted, fontSize = 16.sp) } } }
        Spacer(Modifier.height(28.dp)) }
    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            containerColor = c.plate,
            title = { Text("清理图片缓存？", color = c.ink, style = GalleryType.title) },
            text = {
                Text(
                    "将清空特展墙图和通用图片缓存，之后可在 Wi-Fi 下重新缓存。" +
                        "收藏、历史、设置、每日离线画作、小组件与已保存图片不受影响。",
                    color = c.muted, style = GalleryType.body
                ) },
            confirmButton = {
                TextButton(onClick = {
                    showClearCacheDialog = false
                    vm.clearImageCache()
                }) { Text("清理", color = c.accent, style = GalleryType.action) } },
            dismissButton = {
                TextButton(onClick = { showClearCacheDialog = false }) {
                    Text("取消", color = c.muted, style = GalleryType.action) } }
        ) } }
/** 面板：贴墙的一张纸——填充、无描边、2dp 圆角（既有「容器不描边」约定）。 */
@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalThemeColors.current
    Column( Modifier.fillMaxWidth().clip(RoundedCornerShape(2.dp)).background(c.plate).padding(horizontal = 18.dp, vertical = 4.dp)
    ) { content() } }
@Composable
private fun Selector(current: String, options: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val c = LocalThemeColors.current
    Box {
        TextButton(onClick = { expanded = true }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)) {
            Text("$current ▾", color = c.accent, style = GalleryType.action) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = c.plate) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, style = GalleryType.item, color = c.ink) },
                    onClick = { expanded = false; onSelect(value) }
                ) } } } }

private fun formatCacheBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Locale.US, "%.2f GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(Locale.US, "%.1f MB", bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> String.format(Locale.US, "%.0f KB", bytes / (1L shl 10).toDouble())
    else -> "$bytes B" }
