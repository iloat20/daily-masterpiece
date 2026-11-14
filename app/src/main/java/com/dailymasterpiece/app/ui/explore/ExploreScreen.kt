package com.dailymasterpiece.app.ui.explore

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.repo.ExploreItem
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import androidx.compose.foundation.lazy.grid.GridItemSpan
import com.dailymasterpiece.app.data.repo.ArtCollection
import com.dailymasterpiece.app.ui.common.Wings
import com.dailymasterpiece.app.ui.nav.ExploreKey
import com.dailymasterpiece.app.ui.vmFactory
import java.time.LocalDate

private val CATS = listOf("全部", "油画", "版画", "中国画", "日本画", "其他")

@Composable
fun ExploreScreen(
    key: ExploreKey,
    onOpenDetail: (String) -> Unit,
    onOpenCollection: (String) -> Unit = {}
) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: ExploreViewModel = viewModel(factory = vmFactory { ExploreViewModel(container.exploreRepository) })
    // A detail-page label arrives as a typed key: each pushed key gets a
    // fresh view-model (scoped by the entry decorator), so applying the
    // filters once per instance can never reset a search the user edited.
    LaunchedEffect(key) {
        if (key.source.isNotBlank() || key.query.isNotBlank() || key.category.isNotBlank()) {
            vm.applyRequest(key.source, key.query, key.category)
        }
    }
    val s by vm.state.collectAsStateWithLifecycle()
    val collections = remember { container.collections.all }
    val c = LocalThemeColors.current
    val focus = LocalFocusManager.current
    val wing = Wings.all.firstOrNull { it.key == s.source } ?: Wings.all.first()

    BoxWithConstraints(Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))) {
        val columns = when {
            maxWidth < 600.dp -> 2
            maxWidth < 900.dp -> 3
            else -> 4
        }
        WallGlow(Modifier.matchParentSize())

        Column(
            Modifier.align(Alignment.TopCenter)
                .widthIn(max = 1120.dp)
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            SearchField(
                query = s.query,
                onQuery = vm::setQuery,
                onClear = vm::clearQuery,
                onSearch = { focus.clearFocus() }
            )
            Spacer(Modifier.height(10.dp))

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Wings.all.forEach { w ->
                    WingChip(w.name, selected = s.source == w.key) { vm.setSource(w.key) }
                }
            }

            // Categories only apply while browsing the wing; the count shares
            // this row so the page keeps a single line of secondary text.
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s.query.isBlank()) {
                    Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        CATS.forEach { cat -> CategoryTab(cat, cat == s.category) { vm.setCategory(cat) } }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    buildString {
                        if (s.degraded) append("离线 · ")
                        append("${s.items.size} 件")
                    },
                    color = c.muted, fontSize = 10.sp, maxLines = 1
                )
            }

            Spacer(Modifier.height(10.dp))

            when {
                s.loading && s.items.isEmpty() -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    LoadingFrames(columns)
                }
                s.items.isEmpty() -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    EmptyNotice(
                        text = when {
                            !wing.searchable && s.query.isNotBlank() -> "该展厅不支持关键词检索"
                            s.query.isBlank() -> "此处暂无藏品"
                            else -> "没有找到「${s.query.trim()}」"
                        },
                        action = if (s.degraded) "重新检索" else null,
                        onAction = if (s.degraded) ({ vm.refresh() }) else null
                    )
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Curated entry point: only while browsing the whole hall —
                    // a search or a category filter means the reader already
                    // knows what they are looking for.
                    if (collections.isNotEmpty() && s.query.isBlank() && s.category == "全部") {
                        item(span = { GridItemSpan(maxLineSpan) }, contentType = "collection") {
                            CollectionStrip(collections, onOpenCollection)
                        }
                    }
                    itemsIndexed(
                        s.items,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "tile" }
                    ) { index, item ->
                        ArtworkTile(item, animate = index < 8) { onOpenDetail(item.id) }
                    }
                }
            }
        }
    }
}

/** One soft pool of ceiling light; nothing else competes with the artworks. */
@Composable
private fun WallGlow(modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Canvas(modifier) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(c.accent.copy(alpha = 0.07f), Color.Transparent),
                center = Offset(size.width * 0.5f, -size.height * 0.04f),
                radius = size.height * 0.55f
            )
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    onClear: () -> Unit,
    onSearch: () -> Unit
) {
    val c = LocalThemeColors.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        Modifier.fillMaxWidth().height(42.dp)
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.matte.copy(alpha = 0.22f), shape)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Search, null, tint = c.muted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(9.dp))
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = c.ink, fontSize = 13.sp),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("搜索艺术家或作品", color = c.muted, fontSize = 12.sp)
                    }
                    inner()
                }
            },
            modifier = Modifier.weight(1f)
        )
        if (query.isNotEmpty()) {
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onClear),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Close, "清除", tint = c.muted, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(4.dp))
        }
    }
}

@Composable
private fun WingChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalThemeColors.current
    val shape = RoundedCornerShape(999.dp)
    Text(
        label,
        color = if (selected) c.onAccent else c.muted,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(shape)
            .background(if (selected) c.accent else Color.Transparent)
            .border(1.dp, if (selected) Color.Transparent else c.matte.copy(alpha = 0.22f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
private fun CategoryTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalThemeColors.current
    Text(
        label,
        color = if (selected) c.ink else c.muted,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
    )
}

/** Framed image on the wall, with a two-line label beneath it. */
@Composable
internal fun ArtworkTile(item: ExploreItem, animate: Boolean, onClick: () -> Unit) {
    val c = LocalThemeColors.current
    var appeared by remember(item.id) { mutableStateOf(!animate) }
    LaunchedEffect(item.id) { appeared = true }
    val alpha by animateFloatAsState(if (appeared) 1f else 0f, tween(220), label = "alpha")
    val candidates = remember(item.imageUrl) { CommonsImage.candidates(item.imageUrl, 600) }
    var attempt by remember(item.imageUrl) { mutableStateOf(0) }

    Column(
        Modifier.graphicsLayer { this.alpha = alpha }.clickable(onClick = onClick)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.78f)
                .background(c.frame)
                .border(1.dp, c.matte.copy(alpha = 0.30f))
        ) {
            AsyncImage(
                model = candidates[attempt.coerceAtMost(candidates.lastIndex)],
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().padding(3.dp),
                onError = { if (attempt < candidates.lastIndex) attempt = attempt + 1 }
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            item.title, color = c.ink, fontSize = 11.5.sp,
            fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp
        )
        if (item.artist.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                item.artist, color = c.muted, fontSize = 9.5.sp,
                fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Empty frames waiting on the wall. */
@Composable
private fun LoadingFrames(columns: Int) {
    val c = LocalThemeColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                repeat(columns) {
                    Box(
                        Modifier.weight(1f).aspectRatio(0.78f)
                            .background(c.surface.copy(alpha = 0.5f))
                            .border(1.dp, c.matte.copy(alpha = 0.18f))
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text("正在布展…", color = c.muted, fontSize = 11.sp, letterSpacing = 2.sp)
    }
}

@Composable
private fun EmptyNotice(text: String, action: String?, onAction: (() -> Unit)?) {
    val c = LocalThemeColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
        Text(text, color = c.muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) { Text(action, color = c.accent, fontSize = 12.sp) }
        }
    }
}

/**
 * The exhibition calendar, anchored like the daily edition: one museum hangs
 * per month, the current show gets the big card, the rest stay browsable in
 * the strip below.
 */
@Composable
private fun CollectionStrip(collections: List<ArtCollection>, onOpen: (String) -> Unit) {
    val c = LocalThemeColors.current
    // Key on the month too: an app left open across a month boundary used to
    // keep showing last month's exhibition as "本月的特展".
    val month = LocalDate.now().monthValue
    val current = remember(collections, month) {
        collections.firstOrNull { it.month == month }
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "特展", color = c.ink, fontSize = 12.sp,
                letterSpacing = 2.sp, fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.weight(1f))
            Text(
                current?.let { "本月 · ${it.title}" } ?: "${collections.size} 个主题",
                color = c.accent, fontSize = 10.sp, maxLines = 1
            )
        }
        Spacer(Modifier.height(10.dp))
        current?.let { CurrentShowCard(it, onOpen) }
        if (collections.size > 1) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                collections.filter { it.id != current?.id }.forEach { CollectionCard(it, onOpen) }
            }
        }
    }
}

/** The month's show, at full width: cover, month badge, title, one-line note. */
@Composable
private fun CurrentShowCard(collection: ArtCollection, onOpen: (String) -> Unit) {
    val c = LocalThemeColors.current
    val cover = collection.works.firstOrNull() ?: return
    val candidates = remember(cover.imageUrl) { CommonsImage.candidates(cover.imageUrl, 900) }
    var attempt by remember(cover.imageUrl) { mutableStateOf(0) }
    Box(
        Modifier.fillMaxWidth().height(150.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable { onOpen(collection.id) }
    ) {
        AsyncImage(
            model = candidates[attempt.coerceAtMost(candidates.lastIndex)],
            contentDescription = collection.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
            onError = { if (attempt < candidates.lastIndex) attempt = attempt + 1 }
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.22f), Color.Black.copy(alpha = 0.80f))
                )
            )
        )
        Text(
            "${collection.month} 月展",
            color = Color.White, fontSize = 9.sp, letterSpacing = 1.sp,
            modifier = Modifier.align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 9.dp, vertical = 4.dp)
        )
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(
                collection.title, color = Color.White, fontSize = 19.sp,
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                collection.note, color = Color.White.copy(alpha = 0.82f),
                fontSize = 10.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text("${collection.works.size} 件 · 按创作年代排列", color = Color.White.copy(alpha = 0.6f), fontSize = 9.sp)
        }
    }
}

@Composable
private fun CollectionCard(collection: ArtCollection, onOpen: (String) -> Unit) {
    val cover = collection.works.firstOrNull() ?: return
    val candidates = remember(cover.imageUrl) { CommonsImage.candidates(cover.imageUrl, 600) }
    var attempt by remember(cover.imageUrl) { mutableStateOf(0) }
    Box(
        Modifier.width(168.dp).height(96.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable { onOpen(collection.id) }
    ) {
        AsyncImage(
            model = candidates[attempt.coerceAtMost(candidates.lastIndex)],
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
            onError = { if (attempt < candidates.lastIndex) attempt = attempt + 1 }
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.04f), Color.Black.copy(alpha = 0.30f), Color.Black.copy(alpha = 0.78f))
                )
            )
        )
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(
                "${collection.month} 月 · ${collection.title}", color = Color.White, fontSize = 12.sp,
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text("${collection.works.size} 件", color = Color.White.copy(alpha = 0.72f), fontSize = 9.sp)
        }
    }
}
