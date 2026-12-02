package com.dailymasterpiece.app.ui.detail

import android.content.Intent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import com.dailymasterpiece.app.domain.Discovery
import com.dailymasterpiece.app.ui.common.ArtworkViewer
import com.dailymasterpiece.app.ui.common.Wings
import com.dailymasterpiece.app.ui.common.DownloadButton
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.GalleryLightPool
import com.dailymasterpiece.app.ui.common.PaintingMount
import com.dailymasterpiece.app.ui.common.SourceBadge
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.common.institutionShortName
import com.dailymasterpiece.app.ui.common.sharedArtworkModifier
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.vmFactory

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DetailScreen(
    id: Int,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onOpenExplore: (source: String, query: String, category: String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val container = (context.applicationContext as DailyApp).container
    val vm: DetailViewModel = viewModel(
        factory = vmFactory {
            DetailViewModel(
                RoomPaintingSource(container.db.paintingDao()),
                RoomPoemSource(container.db.poemDao()),
                container.shareComposer,
                container.cardSaver,
                container.artworkRepository,
                container.favorites
            )
        }
    )
    LaunchedEffect(id) { vm.load(id) }
    val s by vm.state.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current
    val heartScale = remember { Animatable(1f) }
    val heartWasSaved = remember { mutableStateOf(s.saved) }
    val heartSpring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(s.saved) {
        if (heartWasSaved.value == s.saved) return@LaunchedEffect
        heartWasSaved.value = s.saved
        if (s.saved) {
            heartScale.animateTo(1.18f, heartSpring)
        } else {
            heartScale.animateTo(0.88f, heartSpring)
        }
        heartScale.animateTo(1f, heartSpring)
    }

    // The card is drawn on a worker thread; the chooser opens here, on the
    // main thread, and only once per generated file.
    LaunchedEffect(s.shareCard) {
        val file = s.shareCard
        val p = s.painting
        if (file != null && p != null) {
            val send = container.shareComposer.shareIntent(file, p, s.poem)
            // The chooser needs the grant as well; without it the target opens
            // and the picture fails to load.
            val chooser = Intent.createChooser(send, "分享今日画作").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            vm.onShareLaunched()
        }
    }

    Column(
        Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 22.dp)
    ) {
        val p = s.painting
        if (p != null) {
            // Where this painting's labels can lead: the wing that holds the
            // museum, and the artist spelling the museum APIs index (the
            // Chinese name is a local transliteration they never match).
            val wing = Wings.of(p.museum)
            val artistQuery = Discovery.artistQuery(p.artist, p.artistEn)
            val sharedPainting = Modifier.sharedArtworkModifier(
                sharedTransitionScope,
                animatedVisibilityScope,
                key = "today-art-${p.id}"
            )
            // Match the detail mount to the actual canvas instead of parking a
            // landscape inside a fixed 440dp letterbox. Stored dimensions are
            // canonical, so the frame cannot resize while the shared element
            // is flying if Coil's decoded pixels round a ratio differently.
            val storedAspect = p.imageWidth > 0 && p.imageHeight > 0
            var contentAspect by remember(p.id) {
                mutableFloatStateOf(
                    if (storedAspect) {
                        p.imageWidth.toFloat() / p.imageHeight
                    } else {
                        4f / 3f
                    }
                )
            }
            // The heart rides on the mount's top-right corner rather than in a
            // toolbar: this page has no chrome, and the gesture belongs to the
            // artwork. A 38dp disc with a hairline reads as a museum label dot.
            Box(Modifier.fillMaxWidth()) {
                // The 1.14 lighting layer sits behind the frame, never as a
                // tint over the painting itself. No vertical wall margin here:
                // the frame must start at the same y as Today's frame so the
                // shared element can cross-fade without moving the artwork.
                GalleryLightPool(Modifier.matchParentSize())
                Box(Modifier.fillMaxWidth()) {
                    PaintingMount(
                        // Share the whole mounting, not just the canvas: the
                        // home wall also shares its complete frame. Sharing a
                        // frame-shaped source into a bare painting target was
                        // the scale mismatch that read as a nervous zoom.
                        modifier = sharedPainting.fillMaxWidth(),
                        contentAspect = contentAspect
                    ) {
                        ArtworkViewer(
                            p.commonsUrl,
                            contentDescription = p.title,
                            modifier = Modifier.fillMaxSize(),
                            fill = true,
                            onAspect = {
                                if (!storedAspect) contentAspect = it
                            }
                        )
                    }
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(12.dp).size(38.dp)
                            .clip(CircleShape)
                            .background(c.surface.copy(alpha = 0.92f))
                            .border(1.dp, c.ink.copy(alpha = 0.10f), CircleShape)
                            .semantics { traversalIndex = 0f }
                            .clickable(enabled = !s.togglingSave) { vm.toggleSaved() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (s.saved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (s.saved) "取消收藏" else "收藏",
                            tint = if (s.saved) c.accent else c.ink,
                            modifier = Modifier.size(17.dp).graphicsLayer {
                                scaleX = heartScale.value
                                scaleY = heartScale.value
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(p.title, color = c.ink, fontSize = 26.sp, fontFamily = GoogleSans, fontWeight = FontWeight.Bold)
            Text(p.titleEn, color = c.muted, fontSize = 12.sp, fontStyle = FontStyle.Italic)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SourceBadge(institutionShortName(p.museum))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (wing != null) "${p.category} ›" else p.category,
                    color = c.accent,
                    fontSize = 10.sp,
                    modifier = if (wing != null) {
                        Modifier.clip(RoundedCornerShape(4.dp))
                            .clickable { onOpenExplore(wing.key, "", p.category) }
                            .padding(2.dp)
                    } else {
                        Modifier
                    }
                )
            }
            Spacer(Modifier.height(16.dp))

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(c.surface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetaRow(
                    "作者", p.artist,
                    // Rijks only filters its browse pool, so an artist link
                    // there would almost always land on an empty hall.
                    onClick = if (wing != null && wing.searchable && artistQuery != null) {
                        { onOpenExplore(wing.key, artistQuery, "全部") }
                    } else {
                        null
                    }
                )
                MetaRow("年代", p.year)
                MetaRow("材质", p.medium)
                if (p.size.isNotBlank()) MetaRow("尺寸", p.size)
                MetaRow(
                    "馆藏", p.museum,
                    onClick = if (wing != null) {
                        { onOpenExplore(wing.key, "", "全部") }
                    } else {
                        null
                    }
                )
                MetaRow("编号", if (p.accession.isNotEmpty()) p.accession else p.department)
            }
            Spacer(Modifier.height(14.dp))
            Text(p.description, color = c.muted, fontSize = 12.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(18.dp))
            DownloadButton(
                "${p.imageWidth} × ${p.imageHeight}",
                s.progress,
                s.done,
                modifier = Modifier.semantics { traversalIndex = 1f }
            ) { vm.download(p.id) }
            Spacer(Modifier.height(6.dp))
            // Both actions belong to the same sheet, so they sit centred under
            // the artwork as a pair rather than stacked at the left margin.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { vm.share(c) },
                    enabled = !s.sharing,
                    modifier = Modifier.semantics { traversalIndex = 2f },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.Outlined.Share, null,
                        tint = if (s.sharing) c.muted else c.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        if (s.sharing) "正在制卡…" else "分享成图",
                        color = if (s.sharing) c.muted else c.accent,
                        fontSize = 12.sp
                    )
                }
                Text(
                    "·",
                    color = c.matte,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
                TextButton(
                    onClick = { vm.save(c) },
                    enabled = !s.savingCard,
                    modifier = Modifier.semantics { traversalIndex = 3f },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.Outlined.SaveAlt, null,
                        tint = when {
                            s.savingCard -> c.muted
                            s.cardSaved -> c.accent
                            else -> c.ink
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        when {
                            s.savingCard -> "正在保存…"
                            s.cardSaved -> "已存到相册"
                            else -> "保存为图片"
                        },
                        color = if (s.cardSaved) c.accent else c.ink,
                        fontSize = 12.sp
                    )
                }
            }
            val hint = when {
                s.shareFailed -> "制卡失败，稍后再试"
                s.saveCardFailed -> "保存失败，检查相册权限后重试"
                else -> null
            }
            if (hint != null) {
                Text(
                    hint,
                    color = c.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        } else {
            EmptyState("未找到该作品，请返回重试")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MetaRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    val c = LocalThemeColors.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = if (onClick != null) 2.dp else 0.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = c.muted, fontSize = 11.sp)
        // Accent colour plus a chevron is the only affordance the row needs:
        // the value itself is the link, exactly like a wall label's cross-reference.
        Text(
            if (onClick != null) "$value ›" else value,
            color = if (onClick != null) c.accent else c.ink,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 16.dp).weight(1f, fill = false),
            maxLines = 2
        )
    }
}
