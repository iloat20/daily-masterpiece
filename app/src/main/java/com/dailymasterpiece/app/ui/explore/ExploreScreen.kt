package com.dailymasterpiece.app.ui.explore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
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
import com.dailymasterpiece.app.ui.common.artworkContentScale
import com.dailymasterpiece.app.ui.common.LocalGalleryWidth
import com.dailymasterpiece.app.ui.common.Wings
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.common.gridColumns
import com.dailymasterpiece.app.ui.common.pagePadding
import com.dailymasterpiece.app.ui.common.sharedArtworkModifier
import com.dailymasterpiece.app.ui.common.wallMaxWidth
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.lazy.grid.GridItemSpan
import com.dailymasterpiece.app.data.repo.ArtCollection
import com.dailymasterpiece.app.ui.nav.ExploreKey
import com.dailymasterpiece.app.ui.vmFactory
import java.time.LocalDate
import kotlin.math.roundToInt
private val CATS = listOf("全部", "油画", "版画", "中国画", "日本画", "其他")
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExploreScreen( key: ExploreKey, sharedTransitionScope: SharedTransitionScope? = null, animatedVisibilityScope: AnimatedVisibilityScope? = null, onOpenDetail: (String) -> Unit,
    onOpenCollection: (String) -> Unit = {}
) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: ExploreViewModel = viewModel(factory = vmFactory { ExploreViewModel(container.exploreRepository, container.settings) })
    LaunchedEffect(key) {
        if (key.source.isNotBlank() || key.query.isNotBlank() || key.category.isNotBlank()) {
            vm.onIntent(ExploreIntent.ApplyRequest(key.source, key.query, key.category)) } }
    val s by vm.state.collectAsStateWithLifecycle()
    var wingOpen by rememberSaveable {
        mutableStateOf(key.source.isNotBlank() || key.query.isNotBlank() || key.category.isNotBlank()) }
    var searchFocused by rememberSaveable { mutableStateOf(false) }
    val showWall = wingOpen || s.query.isNotBlank()
    val collections = remember { container.collections.all }
    val imageCache = container.exhibitionImages
    // 月份只在这里读一次：组合期不能直接问时间，否则每次重组都是一次非确定性输入。
    val month = remember { LocalDate.now(container.clock).monthValue }
    LaunchedEffect(month) {
        val plan = ExhibitionImageCache.plan(collections, month)
        imageCache.warm(plan.priority) }
    val c = LocalThemeColors.current
    val focus = LocalFocusManager.current
    BackHandler(enabled = searchFocused) { focus.clearFocus() }
    val galleryWidth = LocalGalleryWidth.current
    val columns = galleryWidth.gridColumns
    Box(Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))) {
        WallGlow(Modifier.matchParentSize())
        val showCollections = collections.isNotEmpty() && s.query.isBlank() && s.category == "全部"
        val refreshing = s.browseLoading && s.loaded
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox( isRefreshing = refreshing,
            onRefresh = { vm.onIntent(ExploreIntent.Refresh) }, state = pullState,
            modifier = Modifier.align(Alignment.TopCenter).widthIn(max = galleryWidth.wallMaxWidth).fillMaxWidth().fillMaxHeight(),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter)
                ) }
        ) {
            LazyVerticalGrid( columns = GridCells.Fixed(columns), modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = galleryWidth.pagePadding, end = galleryWidth.pagePadding, top = 24.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(if (galleryWidth.isWide) 20.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (galleryWidth.isWide) 28.dp else 22.dp)
        ) {
            if (showCollections) {
                item(key = "collections", span = { GridItemSpan(maxLineSpan) }, contentType = "collections") {
                    CollectionStrip(collections, imageCache, month, onOpenCollection) } }
            item(key = "filters", span = { GridItemSpan(maxLineSpan) }, contentType = "filters") {
                Column(Modifier.fillMaxWidth()) {
                    SearchField( query = s.query, onQuery = { vm.onIntent(ExploreIntent.QueryChanged(it)) }, onClear = { vm.onIntent(ExploreIntent.ClearQuery) },
                        onSearch = { focus.clearFocus(); vm.onIntent(ExploreIntent.SubmitSearch) },
                        onFocusChanged = { searchFocused = it } )
                    Spacer(Modifier.height(18.dp))
                    if (s.query.isBlank()) {
                        MuseumRail( selected = s.source,
                            onSelect = {
                                wingOpen = true
                                vm.onIntent(ExploreIntent.SourceSelected(it)) },
                            siConfigured = container.siConfigured )
                        Spacer(Modifier.height(18.dp)) }
                    if (s.query.isBlank() && !wingOpen) {
                        Text( "点一扇门，进入馆藏", color = c.muted, style = GalleryType.label, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp) )
                    } else {
                        Row( Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (s.query.isBlank()) {
                                Row( Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(24.dp)
                                ) {
                                    CATS.forEach { cat -> CategoryTab(cat, cat == s.category) { vm.onIntent(ExploreIntent.CategorySelected(cat)) } } }
                            } else {
                                Text( "全馆检索 · ${ExploreRepository.SEARCH_ALL_SOURCES.size} 家博物馆", color = c.muted, style = GalleryType.label, maxLines = 1, modifier = Modifier.weight(1f)
                                ) }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                buildString {
                                    if (s.degraded && !s.searching) append("离线 · ")
                                    if (s.searching && s.items.isEmpty()) append("检索中…")
                                    else append("${s.items.size} 件")
                                }, color = c.muted, style = GalleryType.footnote, maxLines = 1
                            ) } } } }
            if (searchFocused && s.query.isBlank() && s.recentSearches.isNotEmpty()) {
                item(key = "recent-searches", span = { GridItemSpan(maxLineSpan) }, contentType = "recent") {
                    RecentSearchesPanel(
                        searches = s.recentSearches,
                        onPick = { query ->
                            focus.clearFocus()
                            vm.onIntent(ExploreIntent.RecentSearchPicked(query)) },
                        onClear = { vm.onIntent(ExploreIntent.ClearRecentSearches) }
                    ) } }
            if (showWall) {
                when {
                    s.loading && s.items.isEmpty() -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }, contentType = "loading") {
                        Box( Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center
                        ) { LoadingFrames(columns) } }
                    s.items.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                        Box( Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center
                        ) {
                            EmptyNotice(
                                text = when {
                                    s.query.isBlank() -> "此处暂无藏品"
                                    else -> "${ExploreRepository.SEARCH_ALL_SOURCES.size} 家博物馆都没有找到「${s.query.trim()}」"
                                }, action = if (s.degraded) "重新检索" else null,
                                onAction = if (s.degraded) ({ vm.onIntent(ExploreIntent.Refresh) }) else null
                            ) } } else -> itemsIndexed( s.items,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "tile" }
                    ) { index, item ->
                        ArtworkTile( item = item, cache = imageCache, animate = index < 8, sharedTransitionScope = sharedTransitionScope, animatedVisibilityScope = animatedVisibilityScope
                        ) { onOpenDetail(item.id) } } } } } } } }
@Composable
private fun WallGlow(modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Canvas(modifier) {
        // 洗墙光：用中性色而不是 accent，避免整片墙被染成金色。
        drawRect( brush = Brush.radialGradient( colors = listOf(c.surface.copy(alpha = 0.34f), Color.Transparent), center = Offset(size.width * 0.5f, -size.height * 0.04f), radius = size.height * 0.55f )
        ) } }
@Composable
private fun RecentSearchesPanel(searches: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) {
    val c = LocalThemeColors.current
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("最近搜索", color = c.muted, style = GalleryType.label, modifier = Modifier.weight(1f))
            Text("清除记录", color = c.accent, style = GalleryType.footnote, modifier = Modifier.clip(RoundedCornerShape(2.dp)).clickable(onClick = onClear).padding(horizontal = 6.dp, vertical = 4.dp)) }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            searches.forEach { query ->
                Row( Modifier.clip(RoundedCornerShape(2.dp)).background(c.plate).clickable { onPick(query) }.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(query, color = c.ink, style = GalleryType.fact, maxLines = 1, overflow = TextOverflow.Ellipsis) } } } } }
@Composable
private fun SearchField( query: String, onQuery: (String) -> Unit, onClear: () -> Unit, onSearch: () -> Unit,
    onFocusChanged: (Boolean) -> Unit = {}
) {
    val c = LocalThemeColors.current
    val shape = RoundedCornerShape(2.dp)
    val textState = rememberTextFieldState(initialText = query)
    val currentQuery by rememberUpdatedState(query)
    LaunchedEffect(query) {
        if (textState.text.toString() != query) textState.setTextAndPlaceCursorAtEnd(query) }
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }.distinctUntilChanged()
            .collect { if (it != currentQuery) onQuery(it) } }
    Row( Modifier.fillMaxWidth().height(46.dp).clip(shape).background(c.plate).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Search, null, tint = c.muted, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(11.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (textState.text.isEmpty()) {
                Text("全馆搜索艺术家或作品", color = c.muted, style = GalleryType.fact) }
            BasicTextField( state = textState, textStyle = GalleryType.item.copy(color = c.ink), cursorBrush = SolidColor(c.accent), lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = KeyboardActionHandler { onSearch() }, modifier = Modifier.fillMaxWidth().onFocusChanged { onFocusChanged(it.isFocused) }
            ) }
        if (textState.text.isNotEmpty()) {
            Box( Modifier.size(30.dp).clip(RoundedCornerShape(2.dp))
                    .clickable {
                        onClear()
                        textState.setTextAndPlaceCursorAtEnd("")
                    }, contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Close, "清除", tint = c.muted, modifier = Modifier.size(14.dp)) }
            Spacer(Modifier.width(4.dp)) } } }
/** 分类标签：选中 = 墨色 + 一条发丝线，不填色块。 */
@Composable
private fun CategoryTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalThemeColors.current
    Column(
        Modifier.clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label, color = if (selected) c.ink else c.muted, fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal, letterSpacing = 1.2.sp
        )
        Spacer(Modifier.height(6.dp))
        Box(Modifier.width(16.dp).height(1.dp).background(if (selected) c.ink else Color.Transparent))
    } }
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ArtworkTile( item: ExploreItem, cache: ExhibitionImageCache, animate: Boolean, sharedTransitionScope: SharedTransitionScope? = null, animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val c = LocalThemeColors.current
    var appeared by remember(item.id) { mutableStateOf(!animate) }
    LaunchedEffect(item.id) { appeared = true }
    val alpha by animateFloatAsState(if (appeared) 1f else 0f, tween(260), label = "alpha")
    val sharedImage = Modifier.sharedArtworkModifier( sharedTransitionScope, animatedVisibilityScope,
        key = "explore-art-${item.id}" )
    Column(
        Modifier.graphicsLayer { this.alpha = alpha }.clickable(onClick = onClick)
    ) {
        // 迷你装裱：卡纸窗口 + 极淡的框线，是全 app 允许保留的「边框」之一。
        Box( Modifier.fillMaxWidth().aspectRatio(0.78f).then(sharedImage).background(c.matBoard).border(1.dp, c.frame.copy(alpha = 0.55f))
        ) {
            CachedArtworkImage( url = item.imageUrl, contentDescription = item.title, contentScale = artworkContentScale(item.imageUrl), width = 600, cache = cache, modifier = Modifier.matchParentSize().padding(4.dp)
            ) }
        Spacer(Modifier.height(10.dp))
        Text( item.title, color = c.ink, fontSize = 12.sp, fontFamily = GoogleSans, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp )
        if (item.artist.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text( item.artist, color = c.muted, fontSize = 10.sp, fontFamily = GoogleSans, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis
            ) } } }
@Composable
private fun LoadingFrames(columns: Int) {
    val c = LocalThemeColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                repeat(columns) {
                    Box( Modifier.weight(1f).aspectRatio(0.78f).background(c.plate.copy(alpha = 0.6f))
                    ) } }
            Spacer(Modifier.height(18.dp)) }
        Spacer(Modifier.height(10.dp))
        Text("正在布展…", color = c.muted, style = GalleryType.label) } }
@Composable
private fun EmptyNotice(text: String, action: String?, onAction: (() -> Unit)?) {
    val c = LocalThemeColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
        Text(text, color = c.muted, style = GalleryType.fact, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onAction) { Text(action, color = c.accent, style = GalleryType.action) } } } }
@Composable
private fun CollectionStrip( collections: List<ArtCollection>, cache: ExhibitionImageCache, month: Int, onOpen: (String) -> Unit
) {
    val c = LocalThemeColors.current
    val status by cache.status.collectAsStateWithLifecycle()
    val current = remember(collections, month) {
        collections.firstOrNull { it.month == month } }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text( "特展", color = c.ink, style = GalleryType.section )
            Spacer(Modifier.width(10.dp))
            Text( "每月一题", color = c.muted, style = GalleryType.footnote, modifier = Modifier.padding(bottom = 1.dp) )
            Spacer(Modifier.weight(1f))
            Text(
                current?.let { "本月 · ${romanMonth(it.month)}" } ?: "${collections.size} 个主题", color = c.accent, style = GalleryType.footnote, maxLines = 1
            ) }
        Spacer(Modifier.height(14.dp))
        if (status.pending > 0) {
            CacheNotice(status)
            Spacer(Modifier.height(12.dp)) }
        current?.let { CurrentShowCard(it, cache, onOpen) }
        if (collections.size > 1) {
            Spacer(Modifier.height(14.dp))
            Row( Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                collections.filter { it.id != current?.id }.forEach {
                    CollectionCard(it, cache, onOpen) } } } } }
@Composable
private fun CacheNotice(status: ExhibitionImageCache.Status) {
    val c = LocalThemeColors.current
    val mb = (status.pending * ExhibitionImageCache.AVG_CACHE_KB / 1024f).roundToInt().coerceAtLeast(1)
    val text = if (status.metered) {
        "移动数据下已暂停 · 连接 Wi-Fi 后自动缓存剩余 ${status.pending} 张（约 $mb MB）"
    } else {
        "正在 Wi-Fi 下缓存特展图片 · 剩余 ${status.pending} 张（约 $mb MB）" }
    Row( Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(3.dp).clip(CircleShape).background(c.muted))
        Spacer(Modifier.width(8.dp))
        Text(text, color = c.muted, style = GalleryType.footnote, lineHeight = 15.sp) } }
@Composable
private fun CurrentShowCard( collection: ArtCollection, cache: ExhibitionImageCache, onOpen: (String) -> Unit
) {
    val c = LocalThemeColors.current
    val shape = RoundedCornerShape(2.dp)
    Column( Modifier.fillMaxWidth().clip(shape).background(exhibitionWallBrush(c.frame, c.wall))
            .clickable { onOpen(collection.id) }
    ) {
        Row( Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            ExhibitionSeal(collection.month)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text( "本月的特展", color = Color.White.copy(alpha = 0.55f), style = GalleryType.label )
                Spacer(Modifier.height(3.dp))
                Text( exhibitionCredit(collection), color = Color.White.copy(alpha = 0.78f), style = GalleryType.footnote, maxLines = 1, overflow = TextOverflow.Ellipsis
                ) }
            Spacer(Modifier.width(10.dp))
            Text(
                "${collection.works.size} 件", color = Color.White.copy(alpha = 0.55f), style = GalleryType.footnote
            ) }
        Box( Modifier.fillMaxWidth().height(132.dp).padding(horizontal = 16.dp)
        ) {
            ExhibitionWall(collection, cache, Modifier.fillMaxSize(), slots = 4) }
        Spacer(Modifier.height(14.dp))
        Box( Modifier.fillMaxWidth().background(exhibitionLabelBackdrop()).padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            ExhibitionLabel(collection) } } }
@Composable
private fun CollectionCard( collection: ArtCollection, cache: ExhibitionImageCache, onOpen: (String) -> Unit
) {
    val c = LocalThemeColors.current
    val shape = RoundedCornerShape(2.dp)
    Column( Modifier.width(184.dp).clip(shape).background(exhibitionWallBrush(c.frame, c.wall))
            .clickable { onOpen(collection.id) }
    ) {
        Box(Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 9.dp, vertical = 9.dp)) {
            ExhibitionDuo(collection, cache, Modifier.fillMaxSize()) }
        Box( Modifier.fillMaxWidth().background(exhibitionLabelBackdrop()).padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text( romanMonth(collection.month), color = c.sealInk, fontSize = 9.sp, fontFamily = GoogleSans, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp )
                    Spacer(Modifier.width(7.dp))
                    Text( collection.title, color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontFamily = GoogleSans, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    ) }
                Spacer(Modifier.height(4.dp))
                Text(
                    "${collection.tagline} · ${collection.works.size} 件", color = Color.White.copy(alpha = 0.55f), style = GalleryType.footnote, maxLines = 1, overflow = TextOverflow.Ellipsis
                ) } } } }
