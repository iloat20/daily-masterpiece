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
import androidx.compose.foundation.shape.CircleShape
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
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.data.repo.ExploreItem
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.CachedArtworkImage
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import androidx.compose.foundation.lazy.grid.GridItemSpan
import com.dailymasterpiece.app.data.repo.ArtCollection
import com.dailymasterpiece.app.ui.common.Wings
import com.dailymasterpiece.app.ui.nav.ExploreKey
import com.dailymasterpiece.app.ui.vmFactory
import java.time.LocalDate
import kotlin.math.roundToInt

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
    val imageCache = container.exhibitionImages
    // The app warms the whole year at startup on Wi-Fi. Re-arm just the
    // visible part here in case the first run was offline or paused on mobile
    // data; the cache itself holds the plan until an unmetered link appears.
    LaunchedEffect(Unit) {
        val plan = ExhibitionImageCache.plan(collections, LocalDate.now().monthValue)
        imageCache.warm(plan.priority)
    }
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

        // The exhibitions come first: this page is a curated calendar, not a
        // search box with a shop window under it. Search and the wing filters
        // ride along in the same scroll, so nothing sits pinned above the shows.
        val showCollections =
            collections.isNotEmpty() && s.query.isBlank() && s.category == "全部"

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.align(Alignment.TopCenter)
                .widthIn(max = 1120.dp)
                .fillMaxWidth()
                .fillMaxHeight(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (showCollections) {
                item(key = "collections", span = { GridItemSpan(maxLineSpan) }, contentType = "collections") {
                    CollectionStrip(collections, imageCache, onOpenCollection)
                }
            }
            item(key = "filters", span = { GridItemSpan(maxLineSpan) }, contentType = "filters") {
                Column(Modifier.fillMaxWidth()) {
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

                    // Categories only apply while browsing the wing; the count
                    // shares this row so the page keeps one line of secondary text.
                    Row(
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                }
            }

            when {
                s.loading && s.items.isEmpty() -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }, contentType = "loading") {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) { LoadingFrames(columns) }
                }
                s.items.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyNotice(
                            text = when {
                                // Rijks / Tretyakov have no keyword endpoint: the
                                // repository filters the works already on the wall.
                                !wing.searchable && s.query.isNotBlank() ->
                                    "该展厅只在已载入的展品中检索，换个关键词试试"
                                s.query.isBlank() -> "此处暂无藏品"
                                else -> "没有找到「${s.query.trim()}」"
                            },
                            action = if (s.degraded) "重新检索" else null,
                            onAction = if (s.degraded) ({ vm.refresh() }) else null
                        )
                    }
                }
                else -> itemsIndexed(
                    s.items,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "tile" }
                ) { index, item ->
                    ArtworkTile(item, imageCache, animate = index < 8) { onOpenDetail(item.id) }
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
    // Fill only, no outline: an outlined pill read as one more yellow box on
    // the wall. The surface tone separates it from the background by itself.
    Row(
        Modifier.fillMaxWidth().height(42.dp)
            .clip(shape)
            .background(c.surface)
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

/**
 * Wing selector. The active tab everywhere else in the app is the ink colour
 * (BottomNav), so the active wing follows the same convention: a cream pill
 * with wall-toned type, and no outline anywhere — outlined pills read as
 * yellow boxes on this wall.
 */
@Composable
private fun WingChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalThemeColors.current
    val shape = RoundedCornerShape(999.dp)
    Text(
        label,
        color = if (selected) c.wall else c.muted,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(shape)
            .background(if (selected) c.ink else c.surface.copy(alpha = 0.6f))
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
internal fun ArtworkTile(
    item: ExploreItem,
    cache: ExhibitionImageCache,
    animate: Boolean,
    onClick: () -> Unit
) {
    val c = LocalThemeColors.current
    var appeared by remember(item.id) { mutableStateOf(!animate) }
    LaunchedEffect(item.id) { appeared = true }
    val alpha by animateFloatAsState(if (appeared) 1f else 0f, tween(220), label = "alpha")

    Column(
        Modifier.graphicsLayer { this.alpha = alpha }.clickable(onClick = onClick)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.78f)
                .background(c.frame)
                .border(1.dp, c.matte.copy(alpha = 0.30f))
        ) {
            CachedArtworkImage(
                url = item.imageUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                width = 600,
                cache = cache,
                modifier = Modifier.matchParentSize().padding(3.dp)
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
 * per month. This month's show gets a full salon hang; the other eleven stay
 * browsable as small duo-framed cards below.
 */
@Composable
private fun CollectionStrip(
    collections: List<ArtCollection>,
    cache: ExhibitionImageCache,
    onOpen: (String) -> Unit
) {
    val c = LocalThemeColors.current
    val status by cache.status.collectAsStateWithLifecycle()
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
            Spacer(Modifier.width(8.dp))
            Text(
                "EXHIBITIONS · 每月一题", color = c.muted, fontSize = 8.sp, letterSpacing = 1.2.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                current?.let { "本月 · ${romanMonth(it.month)}" } ?: "${collections.size} 个主题",
                color = c.accent, fontSize = 10.sp, maxLines = 1
            )
        }
        Spacer(Modifier.height(10.dp))
        // Only while something is still missing: once every work is on disk
        // the notice disappears instead of nagging the reader forever.
        if (status.pending > 0) {
            CacheNotice(status)
            Spacer(Modifier.height(10.dp))
        }
        current?.let { CurrentShowCard(it, cache, onOpen) }
        if (collections.size > 1) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                collections.filter { it.id != current?.id }.forEach {
                    CollectionCard(it, cache, onOpen)
                }
            }
        }
    }
}

/**
 * Wi-Fi nudge. On mobile data the warm-up is paused, so tell the reader why
 * frames may still be empty and what will happen without any action from them.
 * The estimate uses the measured mean size of a 640px rendition.
 *
 * A caption line, not a boxed alert: no border, no fill — the wall already
 * frames it, and a bordered strip above the salon hang read as a system banner.
 */
@Composable
private fun CacheNotice(status: ExhibitionImageCache.Status) {
    val c = LocalThemeColors.current
    val mb = (status.pending * ExhibitionImageCache.AVG_CACHE_KB / 1024f)
        .roundToInt().coerceAtLeast(1)
    val text = if (status.metered) {
        "移动数据下已暂停 · 连接 Wi-Fi 后自动缓存剩余 ${status.pending} 张（约 $mb MB）"
    } else {
        "正在 Wi-Fi 下缓存特展图片 · 剩余 ${status.pending} 张（约 $mb MB）"
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(4.dp).clip(CircleShape).background(c.seal.copy(alpha = 0.85f)))
        Spacer(Modifier.width(7.dp))
        Text(text, color = c.muted, fontSize = 10.sp, lineHeight = 15.sp)
    }
}

/**
 * This month's show: a wall of four framed works above a museum wall label.
 * The pictures sit on the wall — the text has its own panel underneath, so
 * nothing is written across a painting.
 */
@Composable
private fun CurrentShowCard(
    collection: ArtCollection,
    cache: ExhibitionImageCache,
    onOpen: (String) -> Unit
) {
    val c = LocalThemeColors.current
    val shape = RoundedCornerShape(6.dp)
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(exhibitionWallBrush(c.frame, c.wall))
            .clickable { onOpen(collection.id) }
    ) {
        // Catalogue rail above the hang.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExhibitionSeal(collection.month)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "本月的特展", color = Color.White.copy(alpha = 0.62f),
                    fontSize = 8.sp, letterSpacing = 1.6.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    exhibitionCredit(collection), color = Color.White.copy(alpha = 0.82f),
                    fontSize = 9.sp, letterSpacing = 0.8.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "${collection.works.size} 件", color = Color.White.copy(alpha = 0.6f), fontSize = 9.sp
            )
        }
        // The hang itself: four pictures at different heights and widths.
        Box(
            Modifier.fillMaxWidth().height(126.dp).padding(horizontal = 12.dp)
        ) {
            ExhibitionWall(collection, cache, Modifier.fillMaxSize(), slots = 4)
        }
        Spacer(Modifier.height(11.dp))
        Box(
            Modifier.fillMaxWidth().background(exhibitionLabelBackdrop())
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            ExhibitionLabel(collection)
        }
    }
}

/** A browsable month: two small pictures above a compact wall label. */
@Composable
private fun CollectionCard(
    collection: ArtCollection,
    cache: ExhibitionImageCache,
    onOpen: (String) -> Unit
) {
    val c = LocalThemeColors.current
    val shape = RoundedCornerShape(6.dp)
    Column(
        Modifier.width(178.dp)
            .clip(shape)
            .background(exhibitionWallBrush(c.frame, c.wall))
            .clickable { onOpen(collection.id) }
    ) {
        Box(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 7.dp, vertical = 7.dp)) {
            ExhibitionDuo(collection, cache, Modifier.fillMaxSize())
        }
        Box(
            Modifier.fillMaxWidth().background(exhibitionLabelBackdrop())
                .padding(horizontal = 9.dp, vertical = 8.dp)
        ) {
            // A Box stacks its children on the same origin: the tagline used to
            // be painted straight over the title.
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        romanMonth(collection.month), color = c.seal.copy(alpha = 0.95f),
                        fontSize = 9.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        collection.title, color = Color.White, fontSize = 11.5.sp,
                        fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "${collection.tagline} · ${collection.works.size} 件",
                    color = Color.White.copy(alpha = 0.62f), fontSize = 8.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
