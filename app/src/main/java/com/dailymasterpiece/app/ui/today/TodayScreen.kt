package com.dailymasterpiece.app.ui.today

import androidx.compose.foundation.background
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
import coil3.imageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.awaitCancellation
import com.dailymasterpiece.app.data.img.CommonsImage
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dailymasterpiece.app.ui.common.DateNavigator
import com.dailymasterpiece.app.ui.common.DownloadButton
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.LoadingState
import com.dailymasterpiece.app.ui.common.MuseumLabel
import com.dailymasterpiece.app.ui.common.PaintingFrame
import com.dailymasterpiece.app.ui.common.PoemCard
import com.dailymasterpiece.app.ui.common.Wordmark
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.LocalAppTheme
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

@Composable
fun TodayScreen(vm: TodayViewModel, onOpenDetail: (Int) -> Unit) {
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

    // Warm yesterday/tomorrow into Coil's cache so the next ‹ is instant.
    LaunchedEffect(prefetch) {
        val loader = context.imageLoader
        // Pin the decode size: without it Coil decodes the original master into
        // the memory cache even though the frame only needs 1080px.
        val pending = prefetch.map { url ->
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(CommonsImage.sizedUrl(url, CommonsImage.SCREEN_WIDTH))
                    .size(CommonsImage.SCREEN_WIDTH)
                    .build()
            )
        }
        try {
            awaitCancellation()
        } finally {
            // Rapid day-stepping used to leave every superseded request running.
            pending.forEach { it.dispose() }
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(galleryBrush(c.wall, c.surface))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 22.dp)
    ) {
        Wordmark()
        Spacer(Modifier.height(14.dp))
        DateNavigator(
            dateLabel = s.dateLabel,
            canForward = s.canForward,
            onPrev = { vm.shiftDay(-1) },
            onNext = { vm.shiftDay(1) },
            onToday = { vm.resetToday() }
        )
        Spacer(Modifier.height(18.dp))

        val p = s.painting
        val poem = s.poem
        if (p != null && poem != null) {
            PaintingFrame(p.commonsUrl, height = 280)
            Spacer(Modifier.height(14.dp))
            MuseumLabel(p) { onOpenDetail(p.id) }
            Spacer(Modifier.height(12.dp))
            PoemCard(poem, theme)
            Spacer(Modifier.height(16.dp))
            DownloadButton(
                res = "${p.imageWidth} × ${p.imageHeight}",
                progress = null,
                done = false,
                label = "查看大图与下载",
                onClick = { onOpenDetail(p.id) }
            )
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
