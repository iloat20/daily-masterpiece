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
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import android.util.Log
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.repo.AppTheme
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

fun institutionShortName(museum: String): String = when {
    museum.contains("大都会") -> "THE MET"
    museum.contains("克利夫兰") -> "CLEVELAND"
    museum.contains("维多利亚") -> "V&A"
    museum.contains("荷兰") -> "RIJKSMUSEUM"
    museum.contains("盖蒂") -> "GETTY"
    museum.contains("明尼阿波利斯") -> "MIA"
    museum.contains("特列季亚科夫") -> "TRETYAKOV"
    museum.contains("耶鲁") -> "YALE"
    else -> "OPEN ACCESS"
}

@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Column(modifier) {
        Text(
            "每日名画", color = c.ink, fontSize = 25.sp,
            fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, letterSpacing = 3.sp
        )
        Text("DAILY MASTERPIECE", color = c.muted, fontSize = 8.sp, letterSpacing = 2.5.sp)
    }
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Column(modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(c.accent))
            Spacer(Modifier.width(8.dp))
            Text(title, color = c.ink, fontSize = 16.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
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
            .border(1.dp, c.matte.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(4.dp).clip(CircleShape).background(c.accent))
        Spacer(Modifier.width(6.dp))
        Text(text, color = c.ink, fontSize = 8.sp, letterSpacing = 1.sp)
    }
}

/**
 * Gallery mounting, built to read as a physical object on the wall:
 * a lit moulding (top-lit bevel via gradient + highlight edge) casts a real
 * drop shadow; inside, the paper mat is cut as a window whose inner edges
 * shade the painting — the depth cue real frames live on.
 */
@Composable
fun PaintingFrame(
    url: String,
    modifier: Modifier = Modifier,
    height: Int = 260
) {
    val c = LocalThemeColors.current
    var error by remember(url) { mutableStateOf(false) }
    var loading by remember(url) { mutableStateOf(true) }
    var loaded by remember(url) { mutableStateOf(false) }
    // Deliberately not keyed by url: the outgoing painting stays on the wall
    // while the next one decodes, so stepping through days never blanks out.
    var onWall by remember { mutableStateOf<ImageBitmap?>(null) }
    // The held bitmap is a full-size decoded frame; release it when the wall
    // leaves composition so Coil can evict it from the memory cache.
    DisposableEffect(Unit) { onDispose { onWall = null } }
    val fade by animateFloatAsState(
        targetValue = if (loaded) 1f else 0f,
        animationSpec = tween(180),
        label = "painting-fade"
    )
    // A blocked Commons host must not leave the frame empty: step through the
    // CDN thumbnail -> FilePath -> original candidates on each load failure.
    val candidates = remember(url) { CommonsImage.candidates(url, CommonsImage.SCREEN_WIDTH) }
    var attempt by remember(url) { mutableStateOf(0) }
    val request = candidates[attempt.coerceAtMost(candidates.lastIndex)]

    Box(
        modifier.fillMaxWidth().height(height.dp)
            .shadow(elevation = 12.dp, shape = RoundedCornerShape(3.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(3.dp))
            .background(
                // Moulding bevel: light falls from above the wall.
                Brush.verticalGradient(
                    listOf(lerp(c.frame, Color.White, 0.08f), c.frame, lerp(c.frame, Color.Black, 0.24f))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(3.dp))
    ) {
        // Moulding depth: the inner edge sits in shadow before the mat begins.
        Box(Modifier.matchParentSize().padding(1.dp).border(1.dp, Color.Black.copy(alpha = 0.28f), RectangleShape))
        Box(Modifier.matchParentSize().padding(14.dp)) {
            // The mat: paper breathing room, its own inner edge shaded.
            Box(Modifier.matchParentSize().background(c.matBoard).border(1.dp, Color.Black.copy(alpha = 0.14f), RectangleShape)) {
                Box(Modifier.matchParentSize().padding(9.dp)) {
                    // Mat window: two soft rims shade the painting inward.
                    Box(Modifier.matchParentSize().border(2.dp, Color.Black.copy(alpha = 0.08f), RectangleShape)) {
                        Box(Modifier.matchParentSize().border(1.dp, Color.Black.copy(alpha = 0.18f), RectangleShape)) {
                            onWall?.let { bitmap ->
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                            AsyncImage(
                                model = request,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                // Deferred read: an animation frame must not
                                // recompose the whole framed-picture subtree.
                                modifier = Modifier.matchParentSize().graphicsLayer { alpha = fade },
                                onLoading = { loading = true; error = false },
                                onSuccess = {
                                    loading = false
                                    error = false
                                    loaded = true
                                    // Cache the decoded bitmap so the frame keeps its picture
                                    // on the next url change instead of falling back to a spinner.
                                    (it.result.image as? coil3.BitmapImage)?.bitmap?.asImageBitmap()?.let { bmp -> onWall = bmp }
                                },
                                onError = {
                                    loading = false
                                    error = true
                                    Log.e("PaintingFrame", "load failed $request", it.result.throwable)
                                    if (attempt < candidates.lastIndex) attempt = attempt + 1
                                }
                            )
                            // Spotlight: soft top light + gentle bottom vignette.
                            Box(
                                Modifier.matchParentSize().background(
                                    Brush.verticalGradient(
                                        listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, Color.Black.copy(alpha = 0.22f))
                                    )
                                )
                            )
                            if (loading && onWall == null) {
                                Box(
                                    Modifier.matchParentSize().background(
                                        Brush.verticalGradient(listOf(c.surface.copy(alpha = 0.75f), c.frame.copy(alpha = 0.9f)))
                                    ),
                                    contentAlignment = Alignment.Center
                                ) { CircularProgressIndicator(color = c.accent, modifier = Modifier.size(26.dp), strokeWidth = 2.dp) }
                            }
                            if (error && onWall == null) {
                                Box(Modifier.matchParentSize().background(c.wall.copy(alpha = 0.88f)), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("图像暂时无法载入", color = c.ink, fontSize = 12.sp, fontFamily = FontFamily.Serif)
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
                }
            }
        }
    }
}


@Composable
fun DateNavigator(
    dateLabel: String,
    canForward: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalThemeColors.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FilledIconButton(
            onClick = onPrev,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = c.surface, contentColor = c.ink)
        ) { Icon(Icons.Outlined.ChevronLeft, "前一天") }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(dateLabel, color = c.ink, fontSize = 13.sp, fontFamily = FontFamily.Serif, textAlign = TextAlign.Center)
            if (canForward) {
                TextButton(onClick = onToday, contentPadding = PaddingValues(0.dp)) {
                    Text("回到今天", color = c.accent, fontSize = 10.sp)
                }
            }
        }
        FilledIconButton(
            onClick = onNext, enabled = canForward,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = c.surface, contentColor = c.ink,
                disabledContainerColor = c.surface.copy(alpha = 0.4f),
                disabledContentColor = c.muted.copy(alpha = 0.5f)
            )
        ) { Icon(Icons.Outlined.ChevronRight, "后一天") }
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
    Column(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(c.surface)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Text(p.artist, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Text(p.title, color = c.ink, fontSize = 21.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, lineHeight = 27.sp)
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

/**
 * A verse set like an inscription beside the work: a small caption, the line
 * in serif, its source set off by a short rule — nothing stamped or barred.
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
            poem.line, color = c.ink, fontSize = 17.sp, fontFamily = FontFamily.Serif,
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
            Box(
                Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
                    .background(c.matte.copy(alpha = 0.25f))
            ) {
                Box(
                    Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp)
                        .clip(RoundedCornerShape(2.dp)).background(c.accent)
                )
            }
        }
    }
}

@Composable
fun LoadingState(text: String = "正在布展…", modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = c.accent, modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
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
                .border(1.dp, c.matte.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) { Text("藏", color = c.accent, fontSize = 20.sp, fontFamily = FontFamily.Serif) }
        Spacer(Modifier.height(12.dp))
        Text(text, color = c.muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onAction, shape = RoundedCornerShape(999.dp)) {
                Text(actionLabel, color = c.accent, fontSize = 12.sp)
            }
        }
    }
}
