package com.dailymasterpiece.app.ui.today
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailymasterpiece.app.data.img.DailyImageCache
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.LoadingState
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.detail.DetailScreen
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
/**
 * 首页：不再是「一张框好的画 + 墙签 + 诗句卡」，而是今天这件作品自己的详情页。
 *
 * 2026-12-05 起取消独立首页——点画进详情会经过一次共享元素 + 淡入淡出，画在两张页面
 * 里同时存在、尺寸又不同，进也闪一下、退也闪一下。既然每日一画本来就只有一件作品，
 * 首页直接按详情页排：画、展签、诗句、下载与动作轨，同一套版式，没有跳转就没有闪。
 */
@Composable
fun TodayHome( vm: TodayViewModel, cache: DailyImageCache, onOpenExplore: (source: String, query: String, category: String) -> Unit,
    onImmersiveChange: (Boolean) -> Unit = {}
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.onResume() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) } }
    LaunchedEffect(s.epochDay) { vm.markViewed() }
    val prefetch by vm.prefetchUrls.collectAsStateWithLifecycle()
    LaunchedEffect(prefetch, cache) { cache.warm(prefetch) }
    val p = s.painting
    if (p != null) {
        DetailScreen(
            id = p.id,
            onOpenExplore = onOpenExplore,
            // 回溯日也走同一个详情页，但只有真正的「今天」才把已解码的图交给小组件。
            isTodaySurface = s.epochDay == s.todayEpoch,
            onImmersiveChange = onImmersiveChange
        )
        return }
    Box(Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface)), contentAlignment = Alignment.Center) {
        when {
            s.loading -> LoadingState()
            s.error != null -> EmptyState(s.error!!, actionLabel = "重试", onAction = { vm.retry() })
            else -> EmptyState("暂无馆藏数据，请重启应用后重试") } } }
