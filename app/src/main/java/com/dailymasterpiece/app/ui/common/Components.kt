package com.dailymasterpiece.app.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import android.util.Log
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.img.DailyImageCache
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.domain.Museums
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

/**
 * Soft gallery-wall gradient used behind every screen. Remembered here so a
 * recomposition does not allocate a new Brush (and force a full-screen redraw)
 * on every 60-second day tick or scroll-driven state change.
 */
@Composable
fun galleryBrush(wall: Color, surface: Color): Brush = remember(wall, surface) {
    Brush.verticalGradient(listOf(wall, surface.copy(alpha = 0.30f), wall))
}

fun institutionShortName(museum: String): String = Museums.shortName(museum)

@Composable
fun SectionHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Column(modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(c.accent))
            Spacer(Modifier.width(8.dp))
            Text(title, color = c.ink, fontSize = 16.sp, fontFamily = GoogleSans, fontWeight = FontWeight.Bold)
        }
        if (subtitle != null) {
            Text(subtitle, color = c.muted, fontSize = 10.sp, modifier = Modifier.padding(start = 11.dp, top = 3.dp))
        }
    }
}

@Composable
fun SourceBadge(text: String, modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Row(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(c.wall.copy(alpha = 0.86f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(4.dp).clip(CircleShape).background(c.accent))
        Spacer(Modifier.width(6.dp))
        Text(text, color = c.ink, fontSize = 8.sp, letterSpacing = 1.sp)
    }
}

/**
 * The physical mounting every hanging of a painting shares: a lit moulding
 * (top-lit bevel via gradient + highlight edge) casts a real drop shadow;
 * inside, the paper mat is cut as a window whose inner edges shade the picture
 * — the depth cue real frames live on. [content] is the picture surface: a
 * static image on the wall, the zoomable viewer on a detail page.
 *
 * [contentAspect] is the painting's own ratio, not the outer frame's ratio.
 * The mount solves for an outer rectangle whose 23dp-per-side mat window is
 * exactly [contentAspect]; that way the picture fills its window without an
 * extra letterbox, and every screen that passes the same canvas ratio gets
 * the same physical mounting. [height] is only the placeholder used before
 * the ratio is known.
 */
@Composable
fun PaintingMount(
    modifier: Modifier = Modifier,
    height: Int = 260,
    contentAspect: Float? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val aspect = contentAspect?.takeIf { it > 0f }
    if (aspect == null) {
        PaintingMountBody(
            modifier.fillMaxWidth().height(height.dp),
            content
        )
    } else {
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val inset = MOUNT_MAT_INSET * 2
            val windowWidth = (maxWidth - inset).coerceAtLeast(1.dp)
            val outerHeight = windowWidth / aspect + inset
            PaintingMountBody(
                Modifier.fillMaxWidth().height(outerHeight),
                content
            )
        }
    }
}

/** 14dp moulding padding + 9dp mat window padding, per side. */
private val MOUNT_MAT_INSET = 23.dp

@Composable
private fun PaintingMountBody(
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val c = LocalThemeColors.current
    val frameLight = Modifier.galleryLight(
        shape = RoundedCornerShape(3.dp),
        intensity = 0.92f,
        specularShininess = 20f,
        diffuseAlpha = 0.12f,
        bevelWidth = 5.dp
    )
    val matLight = Modifier.galleryLight(
        shape = RectangleShape,
        intensity = 0.58f,
        specularColor = c.accent.copy(alpha = 0.72f),
        specularShininess = 30f,
        diffuseAlpha = 0.10f,
        bevelWidth = 2.dp
    )
    Box(
        modifier
            .shadow(elevation = 12.dp, shape = RoundedCornerShape(3.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(3.dp))
    ) {
        // The moulding is a lit surface, but it is a sibling behind the
        // picture: illuminate() wraps the content of the node it is put on, so
        // applying it to the outer Box would shade the painting too.
        Box(
            Modifier.matchParentSize()
                .background(
                    // Moulding bevel: light falls from above the wall.
                    Brush.verticalGradient(
                        listOf(lerp(c.frame, Color.White, 0.08f), c.frame, lerp(c.frame, Color.Black, 0.24f))
                    )
                )
                .then(frameLight)
        )
        // Moulding depth: the inner edge sits in shadow before the mat begins.
        // With a black moulding and a black mat the old black hairlines vanish,
        // so the recess is drawn with a faint light line instead — the lip of
        // the mat catching the wall's light.
        Box(Modifier.matchParentSize().padding(1.dp).border(1.dp, Color.White.copy(alpha = 0.08f), RectangleShape))
        Box(Modifier.matchParentSize().padding(14.dp)) {
            // The mat: paper breathing room, its own inner edge shaded. It is
            // also a separate lit surface, and the image below is drawn after
            // it so no highlight ever lands on the canvas.
            Box(
                Modifier.matchParentSize().background(c.matBoard)
                    .then(matLight)
                    .border(1.dp, Color.White.copy(alpha = 0.06f), RectangleShape)
            )
            Box(Modifier.matchParentSize().padding(9.dp)) {
                // Mat window: two soft rims shade the painting inward.
                Box(Modifier.matchParentSize().border(2.dp, Color.White.copy(alpha = 0.04f), RectangleShape)) {
                    Box(Modifier.matchParentSize().border(1.dp, Color.White.copy(alpha = 0.10f), RectangleShape)) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
fun PaintingFrame(
    url: String,
    cache: DailyImageCache,
    modifier: Modifier = Modifier,
    height: Int = 260,
    // The stored original canvas ratio, used as the placeholder until Coil
    // reports the file it actually decoded. Passing it avoids a frame that is
    // briefly laid out at a different shape from the detail page.
    initialAspect: Float? = null,
    // Fires with the decoded frame every time one paints. The 今日 page uses it
    // to hand the same bitmap to the desktop widget, so the panel does not
    // fetch the museum file a second time (see WidgetSchedule.onTodayPaintingLoaded).
    onLoaded: ((android.graphics.Bitmap) -> Unit)? = null
) {
    val c = LocalThemeColors.current
    var error by remember(url) { mutableStateOf(false) }
    var loading by remember(url) { mutableStateOf(true) }
    var loaded by remember(url) { mutableStateOf(false) }
    // The stored original ratio is canonical when present: both the wall and
    // DetailScreen must keep the same mounting while the shared element flies,
    // so a decoded file round-off must not silently resize the frame.
    val seededAspect = initialAspect?.takeIf { it > 0f }
    // The canvas ratio drives the mount. It is keyed by url so stepping to the
    // next day never lays today's paint into yesterday's frame.
    var contentAspect by remember(url) {
        mutableStateOf(seededAspect)
    }
    // Deliberately not keyed by url: the outgoing painting stays on the wall
    // while the next one decodes, so stepping through days never blanks out.
    var onWall by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade by animateFloatAsState(
        targetValue = if (loaded) 1f else 0f,
        animationSpec = tween(180),
        label = "painting-fade"
    )
    // The disk cache replaces the first network candidate with a local JPEG.
    // It is deliberately kept outside Coil's own best-effort cache: several
    // museum hosts answer `no-store`, which is why the wall went blank offline.
    val cacheRevision by cache.revision.collectAsStateWithLifecycle()
    val candidates = remember(url, cacheRevision) {
        cache.candidates(url, CommonsImage.SCREEN_WIDTH)
    }
    var attempt by remember(url, cacheRevision) { mutableStateOf(0) }
    val request = candidates[attempt.coerceAtMost(candidates.lastIndex)]

    PaintingMount(modifier, height, contentAspect) {
        onWall?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.matchParentSize()
            )
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            // Deferred read: an animation frame must not
            // recompose the whole framed-picture subtree.
            modifier = Modifier.matchParentSize().graphicsLayer { alpha = fade },
            onLoading = { loading = true; error = false },
            onSuccess = {
                loading = false
                error = false
                loaded = true
                // The stored ratio is authoritative when it exists; only a
                // painting without stored dimensions learns its shape from
                // Coil, so the wall and detail page never disagree mid-flight.
                if (seededAspect == null) {
                    val intrinsic = it.painter.intrinsicSize
                    if (intrinsic.width > 0f && intrinsic.height > 0f) {
                        contentAspect = intrinsic.width / intrinsic.height
                    }
                }
                // Cache the decoded bitmap so the frame keeps its picture
                // on the next url change instead of falling back to a spinner.
                (it.result.image as? coil3.BitmapImage)?.bitmap?.let { bmp ->
                    if (seededAspect == null && bmp.height > 0) {
                        contentAspect = bmp.width.toFloat() / bmp.height.toFloat()
                    }
                    onWall = bmp.asImageBitmap()
                    // Same pixels, already paid for: the widget reuses them
                    // instead of issuing its own 800px museum request.
                    runCatching { onLoaded?.invoke(bmp) }
                }
            },
            onError = {
                loading = false
                error = true
                Log.e("PaintingFrame", "load failed $request", it.result.throwable)
                if (attempt < candidates.lastIndex) attempt = attempt + 1
            }
        )
        // The picture is the artifact: no full-frame spotlight or vignette
        // may sit on top of it. The lit moulding and mat are painted behind
        // the canvas in PaintingMount instead.
        if (loading && onWall == null) {
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(listOf(c.surface.copy(alpha = 0.75f), c.frame.copy(alpha = 0.9f)))
                ),
                contentAlignment = Alignment.Center
            ) {
                CircularWavyProgressIndicator(
                    color = c.accent,
                    trackColor = c.matte.copy(alpha = 0.35f),
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        if (error && onWall == null) {
            Box(Modifier.matchParentSize().background(c.wall.copy(alpha = 0.88f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("图像暂时无法载入", color = c.ink, fontSize = 12.sp, fontFamily = GoogleSans)
                    Spacer(Modifier.height(4.dp))
                    Text("请检查网络后返回重试", color = c.muted, fontSize = 10.sp)
                }
            }
        } else if (error) {
            // A stale picture is better than a blank wall, but it must not
            // pass itself off as the painting of the day.
            Text(
                "图像暂时无法载入",
                color = c.ink,
                fontSize = 9.sp,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(c.wall.copy(alpha = 0.72f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

/**
 * Wall label, the way a gallery prints it: maker first, then title, then the
 * physical facts — one hairline separates the tombstone from the reading, and
 * the completion date closes the label instead of leading it.
 */
@Composable
fun MuseumLabel(p: Painting, modifier: Modifier = Modifier, onOpenDetail: () -> Unit) {
    val c = LocalThemeColors.current
    val labelLight = Modifier.galleryLight(
        shape = RoundedCornerShape(4.dp),
        intensity = 0.50f,
        specularColor = c.accent.copy(alpha = 0.55f),
        specularShininess = 28f,
        diffuseAlpha = 0.06f,
        bevelWidth = 1.5.dp
    )
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))) {
        // The label card is lit as a surface, but its text must stay above the
        // lighting pass: illuminate() is applied to the background sibling.
        Box(Modifier.matchParentSize().background(c.surface).then(labelLight))
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(p.artist, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(p.title, color = c.ink, fontSize = 21.sp, fontFamily = GoogleSans, fontWeight = FontWeight.Bold, lineHeight = 27.sp)
            if (p.titleEn.isNotBlank() && p.titleEn != p.title) {
                Spacer(Modifier.height(2.dp))
                Text(p.titleEn, color = c.muted, fontSize = 11.sp, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (p.size.isNotBlank()) "${p.medium} · ${p.size}" else p.medium,
                color = c.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.ink.copy(alpha = 0.16f)))
            Spacer(Modifier.height(12.dp))
            Text(p.description, color = c.muted, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp)
            Spacer(Modifier.height(10.dp))
            Text(p.year, color = c.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${p.museum} 藏", color = c.muted, fontSize = 10.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                if (p.accession.isNotEmpty()) {
                    Text(
                        "NO. ${p.accession}", color = c.muted.copy(alpha = 0.75f), fontSize = 9.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp)
                    )
                }
                TextButton(onClick = onOpenDetail, contentPadding = PaddingValues(start = 10.dp)) {
                    Text("详情", color = c.accent, fontSize = 12.sp)
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = c.accent, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}

/**
 * A verse set like an inscription beside the work: a small caption, the line
 * in Google Sans Flex, its source set off by a short rule — nothing stamped or barred.
 */
@Composable
fun PoemCard(poem: Poem, theme: AppTheme, showNote: Boolean = false, modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Column(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(c.surface)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("今日诗句", color = c.muted, fontSize = 9.sp, letterSpacing = 2.sp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.width(18.dp).height(1.dp).background(c.matte.copy(alpha = 0.55f)))
        }
        Spacer(Modifier.height(9.dp))
        Text(
            poem.line, color = c.ink, fontSize = 17.sp, fontFamily = GoogleSans,
            lineHeight = 27.sp, maxLines = if (showNote) 3 else 2, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(7.dp))
        Text("${poem.dynasty} · ${poem.author}《${poem.title}》", color = c.muted, fontSize = 11.sp)
        if (showNote) {
            Spacer(Modifier.height(7.dp))
            Text(poem.appreciation, color = c.muted, fontSize = 11.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun DownloadButton(
    res: String,
    progress: Float?,
    done: Boolean,
    label: String = "下载原图",
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = LocalThemeColors.current
    Column(modifier.fillMaxWidth()) {
        Button(
            onClick = onClick,
            enabled = progress == null && !done,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
        ) {
            Icon(if (done) Icons.Outlined.Check else Icons.Outlined.Download, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    done -> "已保存到相册"
                    progress != null -> "下载中 ${(progress * 100).toInt()}%"
                    else -> "$label · $res"
                },
                fontSize = 13.sp, fontWeight = FontWeight.Medium
            )
        }
        if (progress != null) {
            Spacer(Modifier.height(8.dp))
            // M3 Expressive's determinate wavy track: the download's own
            // progress drives the wave, so the old hand-drawn 3dp fill is gone.
            LinearWavyProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = c.accent,
                trackColor = c.matte.copy(alpha = 0.25f),
                modifier = Modifier.fillMaxWidth().height(10.dp)
            )
        }
    }
}

@Composable
fun LoadingState(text: String = "正在布展…", modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularWavyProgressIndicator(
            color = c.accent,
            trackColor = c.matte.copy(alpha = 0.35f),
            modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(text, color = c.muted, fontSize = 12.sp)
    }
}

@Composable
fun EmptyState(
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = LocalThemeColors.current
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
                .background(c.surface),
            contentAlignment = Alignment.Center
        ) { Text("藏", color = c.accent, fontSize = 20.sp, fontFamily = GoogleSans) }
        Spacer(Modifier.height(12.dp))
        Text(text, color = c.muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onAction) {
                Text(actionLabel, color = c.accent, fontSize = 12.sp)
            }
        }
    }
}
