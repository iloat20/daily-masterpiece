package com.dailymasterpiece.app.ui.today

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dailymasterpiece.app.data.img.DailyImageCache
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.LoadingState
import com.dailymasterpiece.app.ui.common.MuseumLabel
import com.dailymasterpiece.app.ui.common.PaintingFrame
import com.dailymasterpiece.app.ui.common.PoemCard
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.common.sharedArtworkModifier
import com.dailymasterpiece.app.ui.theme.LocalAppTheme
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.widget.WidgetSchedule

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun TodayScreen(
    vm: TodayViewModel,
    cache: DailyImageCache,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onOpenDetail: (Int) -> Unit
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val prefetch by vm.prefetchUrls.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current
    val theme = LocalAppTheme.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.onResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(s.epochDay) { vm.markViewed() }

    // Warm yesterday/tomorrow into the same disk cache as the wall. This is
    // the cache that survives flight mode; Coil's own cache is best-effort
    // because several museum CDNs answer with no-store.
    LaunchedEffect(prefetch, cache) {
        cache.warm(prefetch)
    }
    LaunchedEffect(s.painting?.commonsUrl, cache) {
        s.painting?.commonsUrl?.let { cache.warm(it) }
    }

    Column(
        Modifier.fillMaxSize()
            .background(galleryBrush(c.wall, c.surface))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 22.dp)
    ) {
        val p = s.painting
        val poem = s.poem
        if (p != null && poem != null) {
            // The picture is the page: tapping the mounting opens the detail,
            // so the wall needs no separate "view large / download" control.
            val sharedPainting = Modifier.sharedArtworkModifier(
                sharedTransitionScope,
                animatedVisibilityScope,
                key = "today-art-${p.id}"
            )
            PaintingFrame(
                p.commonsUrl,
                cache = cache,
                height = 440,
                initialAspect = if (p.imageWidth > 0 && p.imageHeight > 0) {
                    p.imageWidth.toFloat() / p.imageHeight
                } else {
                    null
                },
                modifier = sharedPainting.then(
                    Modifier.clickable(onClickLabel = "查看作品详情") { onOpenDetail(p.id) }
                ),
                onLoaded = { source ->
                    // The wall and the panel used to fetch the same museum file
                    // twice; the wall has already decoded it, so hand the pixels
                    // over instead of letting the widget pay another 2–20 s.
                    // Only when the wall hangs today's painting: a timeline
                    // revisit of an archived day must not overwrite the panel.
                    if (s.epochDay == s.todayEpoch) {
                        WidgetSchedule.onTodayPaintingLoaded(context, p.id, source)
                    }
                }
            )
            Spacer(Modifier.height(14.dp))
            MuseumLabel(p) { onOpenDetail(p.id) }
            Spacer(Modifier.height(12.dp))
            PoemCard(poem, theme)
        } else {
            val failure = s.error
            when {
                s.loading -> LoadingState()
                failure != null -> EmptyState(failure, actionLabel = "重试", onAction = { vm.retry() })
                else -> EmptyState("暂无馆藏数据，请重启应用后重试")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
