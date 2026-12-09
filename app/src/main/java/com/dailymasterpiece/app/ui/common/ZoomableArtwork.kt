package com.dailymasterpiece.app.ui.common
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
@Composable
fun ArtworkViewer(
    url: String,
    modifier: Modifier = Modifier,
    height: Int = 380,
    contentDescription: String? = null,
    fill: Boolean = false,
    nativeSize: Boolean = false,
    onAspect: ((Float) -> Unit)? = null,
    onTap: (() -> Unit)? = null,
    onImageLoaded: ((Bitmap) -> Unit)? = null
) {
    val sizing = if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(height.dp)
    Box(modifier.then(sizing)) {
        ZoomableArtwork(
            url = url,
            contentDescription = contentDescription,
            modifier = Modifier.matchParentSize(),
            onAspect = onAspect,
            onTap = onTap,
            onImageLoaded = onImageLoaded,
            nativeSize = nativeSize
        ) } }
@Composable
private fun ZoomableArtwork(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    onAspect: ((Float) -> Unit)? = null,
    onTap: (() -> Unit)? = null,
    onImageLoaded: ((Bitmap) -> Unit)? = null,
    nativeSize: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = LocalThemeColors.current
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }
    var container by remember { mutableStateOf(Size.Zero) }
    var intrinsic by remember(url) { mutableStateOf(Size.Zero) }
    var nativeScale by remember(url) { mutableFloatStateOf(1f) }
    var nativeInitialized by remember(url) { mutableStateOf(false) }
    var nativeContainer by remember(url) { mutableStateOf(Size.Zero) }
    var aspectReported by remember(url) { mutableFloatStateOf(0f) }
    var sharpWanted by remember(url) { mutableStateOf(false) }
    var sharpLoaded by remember(url) { mutableStateOf(false) }
    var sharpFailed by remember(url) { mutableStateOf(false) }
    var showThumb by remember(url) { mutableStateOf(false) }
    var loading by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }
    val currentOnTap by rememberUpdatedState(onTap)
    val baseWidth = if (nativeSize) NATIVE_WIDTH else CommonsImage.SCREEN_WIDTH
    val baseCandidates = remember(url, baseWidth) { CommonsImage.candidates(url, baseWidth) }
    var baseAttempt by remember(url) { mutableIntStateOf(0) }
    val baseRequest = remember(url, baseAttempt, nativeSize) {
        ImageRequest.Builder(context)
            .data(baseCandidates[baseAttempt.coerceAtMost(baseCandidates.lastIndex)])
            .crossfade(120)
            .apply { if (nativeSize) size(NATIVE_WIDTH) }
            .build() }
    // 2048px 详图：磁盘缓存开启——同一 URL 不再每次放大都重下；内存缓存仍关闭，
    // 避免一张 2048 位图长期占着堆内存。viewerUrl/sizedUrl 对各馆都由入库的原始
    // URL 确定性派生（Commons 缩略路径、Smithsonian max 参数、IIIF region 替换等），
    // 不带随机/时间戳，磁盘缓存键稳定；若个别馆原始 URL 自带签名参数，只会按 URL miss，
    // 属数据层策略，这里不改。
    val sharpRequest = remember(url) {
        ImageRequest.Builder(context).data(CommonsImage.viewerUrl(url, 2048)).size(2048)
            .memoryCachePolicy(CachePolicy.DISABLED).crossfade(220)
            .build() }
    val sharpAlpha by animateFloatAsState( targetValue = if (sharpLoaded) 1f else 0f, animationSpec = tween(220), label = "sharp" )
    // 慢网先铺一张 320px 小图，底图落位后淡入盖住；快速命中缓存时 220ms 内就结束，
    // 这张小图根本不会发起请求，不会给每次打开详情都添一次多余下载。
    LaunchedEffect(url, loading, failed) {
        if (!loading || failed) {
            showThumb = false
            return@LaunchedEffect }
        delay(THUMB_DELAY_MS)
        if (loading && !failed) showThumb = true }
    val thumbRequest = remember(url) {
        ImageRequest.Builder(context).data(CommonsImage.sizedUrl(url, THUMB_WIDTH)).size(THUMB_WIDTH)
            .crossfade(120)
            .build() }
    val minScale = if (nativeSize) nativeScale else ZoomMath.MIN_SCALE
    val maxScale = if (nativeSize) maxOf(MAX_SCALE, nativeScale) else MAX_SCALE
    // Native mode starts at 1 image pixel = 1 screen pixel. The base bitmap is
    // deliberately larger than normal so the user can actually pan at 100%.
    LaunchedEffect(nativeSize, intrinsic, container) {
        if (!nativeSize) return@LaunchedEffect
        if (intrinsic.width <= 0f || intrinsic.height <= 0f ||
            container.width <= 0f || container.height <= 0f) return@LaunchedEffect
        val fitted = ZoomMath.fittedSize(intrinsic, container)
        if (fitted.width <= 0f) return@LaunchedEffect
        val targetNative = intrinsic.width / fitted.width
        if (!nativeInitialized) {
            nativeScale = targetNative
            scale = targetNative
            offset = Offset.Zero
            nativeContainer = container
            nativeInitialized = true
        } else if (nativeContainer != container) {
            // Entering immersion removes the tab bar and system bars, which
            // changes the container height. Keep the user's relative zoom but
            // re-anchor 100% to the new 1:1 scale.
            val relativeZoom = if (nativeScale > 0f) scale / nativeScale else 1f
            nativeScale = targetNative
            scale = (targetNative * relativeZoom).coerceIn(targetNative, maxOf(MAX_SCALE, targetNative))
            offset = Offset.Zero
            nativeContainer = container
        } }
    Box( modifier.clipToBounds()
            .onSizeChanged { container = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(url, nativeSize, nativeScale) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.none { it.pressed }) break
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (zoomChange == 1f && panChange == Offset.Zero) continue
                        val fitted = ZoomMath.fittedSize(intrinsic, container)
                        val panBounds = ZoomMath.maxOffset(scale, fitted, container)
                        if (event.changes.count { it.pressed } < 2 && panBounds == Offset.Zero) continue
                        val next = ZoomMath.transform(
                            current = ZoomMath.Transform(scale, offset),
                            centroid = event.calculateCentroid(),
                            container = container,
                            fitted = fitted,
                            pan = panChange,
                            zoom = zoomChange,
                            maxScale = maxScale,
                            minScale = minScale
                        )
                        scale = next.scale
                        offset = next.offset
                        if (!nativeSize && !sharpWanted && !sharpFailed && next.scale >= SHARP_AT) sharpWanted = true
                        event.changes.forEach { if (it.pressed) it.consume() } } } }
            .pointerInput(url, onTap != null, nativeSize, nativeScale) {
                detectTapGestures(
                    onTap = { currentOnTap?.invoke() },
                    onDoubleTap = { tap ->
                    val reset = if (nativeSize) nativeScale else 1f
                    val target = if (scale > reset * 1.01f) reset else minOf(maxScale, maxOf(2.5f, reset * 2f))
                    val from = ZoomMath.Transform(scale, offset)
                    val to = ZoomMath.transform(
                        current = from,
                        centroid = tap,
                        container = container,
                        fitted = ZoomMath.fittedSize(intrinsic, container),
                        pan = Offset.Zero,
                        zoom = target / from.scale,
                        maxScale = maxScale,
                        minScale = minScale
                    )
                    scope.launch {
                        animate(0f, 1f, animationSpec = tween(220)) { t, _ ->
                            scale = from.scale + (to.scale - from.scale) * t
                            offset = from.offset + (to.offset - from.offset) * t } }
                }) }
    ) {
        Box(
            Modifier.matchParentSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y }
        ) {
            if (showThumb) {
                AsyncImage( model = thumbRequest, contentDescription = null, contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.Low, modifier = Modifier.matchParentSize() ) }
            AsyncImage( model = baseRequest, contentDescription = contentDescription, contentScale = ContentScale.Fit, filterQuality = FilterQuality.Medium, modifier = Modifier.matchParentSize(),
                onLoading = { loading = true; failed = false },
                onSuccess = {
                    loading = false
                    failed = false
                    val bitmap = (it.result.image as? BitmapImage)?.bitmap
                    bitmap?.let { bmp -> onImageLoaded?.invoke(bmp) }
                    val painterSize = it.painter.intrinsicSize
                    val intrinsicSize = if (painterSize.width > 0f && painterSize.height > 0f) {
                        painterSize
                    } else {
                        bitmap?.let { bmp -> Size(bmp.width.toFloat(), bmp.height.toFloat()) } ?: Size.Zero
                    }
                    intrinsic = intrinsicSize
                    if (intrinsicSize.width > 0f && intrinsicSize.height > 0f) {
                        val ratio = intrinsicSize.width / intrinsicSize.height
                        if (abs(ratio - aspectReported) > 0.001f) {
                            aspectReported = ratio
                            onAspect?.invoke(ratio) } }
                },
                onError = {
                    loading = false
                    failed = true
                    if (baseAttempt < baseCandidates.lastIndex) baseAttempt = baseAttempt + 1 } )
            if (!nativeSize && sharpWanted && !sharpFailed) {
                AsyncImage( model = sharpRequest, contentDescription = null, contentScale = ContentScale.Fit, filterQuality = FilterQuality.High,
                    modifier = Modifier.matchParentSize().graphicsLayer { alpha = sharpAlpha },
                    onSuccess = { sharpLoaded = true },
                    onError = {
                        sharpLoaded = false
                        sharpFailed = true }
                ) } }
        if (loading && !failed) {
            CircularWavyProgressIndicator( color = c.accent, trackColor = c.matte.copy(alpha = 0.35f), modifier = Modifier.align(Alignment.Center).size(24.dp)
            ) }
        if (failed) {
            Text( "图像暂时无法载入", color = c.muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.Center)
            ) } } }
private const val MAX_SCALE = 4f
private const val SHARP_AT = 1.5f
private const val NATIVE_WIDTH = 2048
private const val THUMB_WIDTH = 320
private const val THUMB_DELAY_MS = 220L
