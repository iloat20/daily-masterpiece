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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import kotlinx.coroutines.launch

/**
 * The artwork viewer used by both detail screens.
 *
 * Two things make zooming feel immediate:
 *
 *  - the gesture only writes `scale` / `translation`, which are read inside a
 *    `graphicsLayer` block, so dragging never triggers a recomposition;
 *  - the bitmap is swapped, never re-decoded, while the finger is down.
 *
 * Resolution is tiered: the grid-sized 1080px image is shown first, and a
 * 2048px version is fetched only once the user actually zooms past 1.5x, faded
 * in above the base so the painting never blanks out mid-gesture.
 */
@Composable
fun ArtworkViewer(
    url: String,
    modifier: Modifier = Modifier,
    height: Int = 380,
    contentDescription: String? = null
) {
    // Bare painting: no moulding, no mat, no shadow. A detail page shows the
    // work itself, so nothing is drawn behind it, around it, or over its
    // corners — the rectangle is left unclipped and only the zoom surface
    // remains, which still fits the whole picture inside [height].
    Box(modifier.fillMaxWidth().height(height.dp)) {
        ZoomableArtwork(
            url = url,
            contentDescription = contentDescription,
            modifier = Modifier.matchParentSize()
        )
    }
}

/**
 * Sampling quality is set explicitly on both tiers, because Compose's default
 * (`DefaultFilterQuality`, i.e. `FilterQuality.Low`) is bilinear: at MAX_SCALE
 * the 2048px tier is still upsampled roughly 2x, and bilinear blur is precisely
 * what erases brushwork — the one thing a painting viewer exists to show. A
 * cubic (`High`) sample costs nothing while the finger is still, and `Medium`
 * keeps the base tier cheap during the gesture.
 *
 * This matters more than wide-gamut support here: of the ten reachable sources
 * probed (`tools/probe_all_sources.py`), nine tag their files sRGB (some with an
 * embedded sRGB profile, some with none at all), so there is no P3 data worth
 * preserving on them. Only SMK's thumb host ships Adobe RGB (1998) — 26 of the
 * 969 bundled image URLs — which is the sole place where a P3 decode target
 * would recover anything.
 */
@Composable
private fun ZoomableArtwork(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = LocalThemeColors.current

    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }
    var container by remember { mutableStateOf(Size.Zero) }
    var intrinsic by remember(url) { mutableStateOf(Size.Zero) }
    var sharpWanted by remember(url) { mutableStateOf(false) }
    var sharpLoaded by remember(url) { mutableStateOf(false) }
    // A failed 2048px tier must not be re-requested on every zoom gesture.
    var sharpFailed by remember(url) { mutableStateOf(false) }
    var loading by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }

    // Commons has more than one reachable host; step to the next URL when the
    // current one fails instead of leaving the daily painting blank.
    val baseCandidates = remember(url) { CommonsImage.candidates(url, CommonsImage.SCREEN_WIDTH) }
    var baseAttempt by remember(url) { mutableStateOf(0) }
    val baseRequest = remember(url, baseAttempt) {
        ImageRequest.Builder(context)
            .data(baseCandidates[baseAttempt.coerceAtMost(baseCandidates.lastIndex)])
            .crossfade(120)
            .build()
    }
    val sharpRequest = remember(url) {
        ImageRequest.Builder(context)
            .data(CommonsImage.viewerUrl(url, 2048))
            .size(2048)
            .crossfade(220)
            .build()
    }
    val sharpAlpha by animateFloatAsState(
        targetValue = if (sharpLoaded) 1f else 0f,
        animationSpec = tween(220),
        label = "sharp"
    )

    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { container = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(url) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.none { it.pressed }) break
                        // A single finger only pans once zoomed in; below that the
                        // gesture is left unconsumed so the page still scrolls.
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (zoomChange == 1f && panChange == Offset.Zero) continue
                        if (event.changes.count { it.pressed } < 2 && scale <= 1.005f) continue

                        val next = ZoomMath.transform(
                            current = ZoomMath.Transform(scale, offset),
                            centroid = event.calculateCentroid(),
                            container = container,
                            fitted = ZoomMath.fittedSize(intrinsic, container),
                            pan = panChange,
                            zoom = zoomChange,
                            maxScale = MAX_SCALE
                        )
                        scale = next.scale
                        offset = next.offset
                        if (!sharpWanted && !sharpFailed && next.scale >= SHARP_AT) sharpWanted = true
                        event.changes.forEach { if (it.pressed) it.consume() }
                    }
                }
            }
            .pointerInput(url) {
                detectTapGestures(onDoubleTap = { tap ->
                    val target = if (scale > 1.01f) 1f else 2.5f
                    val from = ZoomMath.Transform(scale, offset)
                    val to = ZoomMath.transform(
                        current = from,
                        centroid = tap,
                        container = container,
                        fitted = ZoomMath.fittedSize(intrinsic, container),
                        pan = Offset.Zero,
                        zoom = target / from.scale,
                        maxScale = MAX_SCALE
                    )
                    scope.launch {
                        animate(0f, 1f, animationSpec = tween(220)) { t, _ ->
                            scale = from.scale + (to.scale - from.scale) * t
                            offset = from.offset + (to.offset - from.offset) * t
                        }
                    }
                })
            }
    ) {
        Box(
            Modifier.matchParentSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
        ) {
            AsyncImage(
                model = baseRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                // Medium (mipmap + bilinear) rather than Compose's Low default:
                // the layer is scaled up to MAX_SCALE by the gesture, so every
                // gesture frame resamples this bitmap well above 1:1. Qualities
                // are documented in the KDoc above the requests.
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.matchParentSize(),
                onLoading = { loading = true; failed = false },
                onSuccess = {
                    loading = false
                    failed = false
                    intrinsic = it.painter.intrinsicSize
                },
                onError = {
                    loading = false
                    failed = true
                    if (baseAttempt < baseCandidates.lastIndex) baseAttempt = baseAttempt + 1
                }
            )
            if (sharpWanted && !sharpFailed) {
                AsyncImage(
                    model = sharpRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    // High (cubic) on the tier that exists to be inspected: at
                    // 4x a 2048px painting is upsampled ~2x, and bilinear blur
                    // is exactly what hides brushwork. See the KDoc note.
                    filterQuality = FilterQuality.High,
                    // Deferred alpha read keeps each fade frame out of composition.
                    modifier = Modifier.matchParentSize().graphicsLayer { alpha = sharpAlpha },
                    onSuccess = { sharpLoaded = true },
                    onError = {
                        // Keep the 1080px layer visible and stop retry loops.
                        sharpLoaded = false
                        sharpFailed = true
                    }
                )
            }
        }

        if (loading && !failed) {
            CircularProgressIndicator(
                color = c.accent,
                modifier = Modifier.align(Alignment.Center).size(24.dp),
                strokeWidth = 2.dp
            )
        }
        if (failed) {
            Text(
                "图像暂时无法载入",
                color = c.muted,
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

private const val MAX_SCALE = 4f

/** Zoom level that triggers the 2048px tier. */
private const val SHARP_AT = 1.5f
