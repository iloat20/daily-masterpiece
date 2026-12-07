package com.dailymasterpiece.app.ui.explore
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.download.safeFileStem
import com.dailymasterpiece.app.data.repo.Downloader
import com.dailymasterpiece.app.data.repo.ExploreItem
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.domain.Museums
import com.dailymasterpiece.app.ui.common.ArtworkViewer
import com.dailymasterpiece.app.ui.common.DownloadButton
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.GalleryLightPool
import com.dailymasterpiece.app.ui.common.HANDSCROLL_ASPECT
import com.dailymasterpiece.app.ui.common.Hairline
import com.dailymasterpiece.app.ui.common.HandscrollStrip
import com.dailymasterpiece.app.ui.common.LoadingState
import com.dailymasterpiece.app.ui.common.LocalGalleryWidth
import com.dailymasterpiece.app.ui.common.PaintingMount
import com.dailymasterpiece.app.ui.common.SectionHeader
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.common.pagePadding
import com.dailymasterpiece.app.ui.common.rememberGalleryWriteGate
import com.dailymasterpiece.app.ui.common.sharedArtworkModifier
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.vmFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
data class ExploreDetailState(
    val item: ExploreItem? = null,
    val loaded: Boolean = false,
    val error: String? = null,
    val progress: Float? = null,
    val done: Boolean = false,
    val downloadFailed: Boolean = false
)
class ExploreDetailViewModel( private val repo: ExploreRepository, private val downloader: Downloader
) : ViewModel() {
    private val _state = MutableStateFlow(ExploreDetailState())
    val state: StateFlow<ExploreDetailState> = _state
    fun load(sourceId: String) = viewModelScope.launch {
        _state.value = ExploreDetailState()
        try {
            _state.value = ExploreDetailState(item = repo.byId(sourceId), loaded = true)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            try { android.util.Log.e("ExploreDetailVM", "load failed for $sourceId", e) } catch (_: Exception) { /* JVM tests */ }
            _state.value = ExploreDetailState(loaded = true, error = "载入失败，请返回重试") } }
    fun download() = viewModelScope.launch {
        val item = _state.value.item ?: return@launch
        _state.value = _state.value.copy(progress = 0f, downloadFailed = false)
        val fileName = safeFileStem(item.title, "artwork") + ".jpg"
        downloader.save(item.printUrl, fileName) { pct -> _state.value = _state.value.copy(progress = pct) }
            .onSuccess { _state.value = _state.value.copy(progress = null, done = true, downloadFailed = false) }
            .onFailure { e ->
                if (e is CancellationException) throw e
                _state.value = _state.value.copy(progress = null, done = false, downloadFailed = true) } } }
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ExploreDetailScreen( sourceId: String, sharedTransitionScope: SharedTransitionScope? = null, animatedVisibilityScope: AnimatedVisibilityScope? = null, onBack: () -> Unit
) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val galleryGate = rememberGalleryWriteGate()
    val vm: ExploreDetailViewModel = viewModel(
        factory = vmFactory { ExploreDetailViewModel(container.exploreRepository, container.mediaStoreDownloader) } )
    LaunchedEffect(sourceId) { vm.load(sourceId) }
    val s by vm.state.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current
    val width = LocalGalleryWidth.current
    Box(Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))) {
        Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(horizontal = width.pagePadding, vertical = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton( onClick = onBack, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp)
                ) { Text("‹ 返回", color = c.accent, style = GalleryType.action) }
                Spacer(Modifier.width(14.dp))
                Text("探索详情", color = c.muted, style = GalleryType.label) }
            Spacer(Modifier.height(18.dp))
            val item = s.item
            when {
                !s.loaded -> LoadingState(text = "正在取画…")
                item != null -> {
                    val museum = Museums.forId(item.id)
                    val sharedPainting = Modifier.sharedArtworkModifier( sharedTransitionScope, animatedVisibilityScope,
                        key = "explore-art-${item.id}" )
                    var contentAspect by remember(item.id) { mutableFloatStateOf(4f / 3f) }
                    val animatedAspect by animateFloatAsState( targetValue = contentAspect, animationSpec = tween(260), label = "exploreDetailAspect" )
                    val handscroll = animatedAspect >= HANDSCROLL_ASPECT
                    Box(Modifier.fillMaxWidth()) {
                        GalleryLightPool(Modifier.matchParentSize())
                        if (handscroll) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                                HandscrollStrip(
                                    url = item.imageUrl,
                                    aspect = animatedAspect,
                                    contentDescription = item.title
                                ) }
                        } else {
                            Box(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                                PaintingMount( modifier = sharedPainting.fillMaxWidth(), contentAspect = animatedAspect
                                ) {
                                    ArtworkViewer( item.imageUrl, contentDescription = item.title, modifier = Modifier.fillMaxSize(), fill = true,
                                        onAspect = { contentAspect = it }
                                    ) } } } }
                    Spacer(Modifier.height(26.dp))
                    Text(item.title, color = c.ink, style = GalleryType.display)
                    Spacer(Modifier.height(8.dp))
                    Text(item.artist, color = c.muted, style = GalleryType.artist)
                    Spacer(Modifier.height(8.dp))
                    SectionHeader("馆藏信息", subtitle = Museums.rightsForId(item.id))
                    DetailRow("来源", museum)
                    Museums.sourceUrlFor(item.id)?.let { sourceUrl ->
                        val uriHandler = LocalUriHandler.current
                        Row( Modifier.fillMaxWidth().padding(vertical = 9.dp).clip(RoundedCornerShape(2.dp))
                                .clickable { uriHandler.openUri(sourceUrl) }, verticalAlignment = Alignment.Top
                        ) {
                            Text("条目", color = c.muted, style = GalleryType.label, modifier = Modifier.width(72.dp))
                            Text("馆方条目永久链接 ↗", color = c.accent, style = GalleryType.fact, modifier = Modifier.weight(1f)) } }
                    DetailRow("分类", item.category)
                    DetailRow("编号", item.id.substringAfter('-'))
                    Spacer(Modifier.height(6.dp))
                    Hairline()
                    Spacer(Modifier.height(26.dp))
                    DownloadButton("", s.progress, s.done) { galleryGate { vm.download() } }
                    if (s.downloadFailed) {
                        Spacer(Modifier.height(10.dp))
                        Text("下载未完成 · 请检查网络后重试", color = c.sealInk, style = GalleryType.footnote) }
                    Spacer(Modifier.height(28.dp))
                }
                else -> EmptyState(
                    s.error ?: "该作品已不在当前缓存中，请返回重新加载",
                    actionLabel = "返回",
                    onAction = onBack
                ) } } } }
@Composable
private fun DetailRow(label: String, value: String) {
    val c = LocalThemeColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = c.muted, style = GalleryType.label, modifier = Modifier.width(72.dp))
        Text(value, color = c.ink, style = GalleryType.fact, modifier = Modifier.weight(1f)) } }
