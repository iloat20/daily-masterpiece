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
import com.dailymasterpiece.app.data.repo.Downloader
import com.dailymasterpiece.app.data.repo.ExploreItem
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.domain.Museums
import com.dailymasterpiece.app.ui.common.ArtworkViewer
import com.dailymasterpiece.app.ui.common.DownloadButton
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.GalleryLightPool
import com.dailymasterpiece.app.ui.common.PaintingMount
import com.dailymasterpiece.app.ui.common.SectionHeader
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.common.sharedArtworkModifier
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.vmFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class ExploreDetailState(val item: ExploreItem? = null, val progress: Float? = null, val done: Boolean = false)

class ExploreDetailViewModel(
    private val repo: ExploreRepository,
    private val downloader: Downloader
) : ViewModel() {
    private val _state = MutableStateFlow(ExploreDetailState())
    val state: StateFlow<ExploreDetailState> = _state

    fun load(sourceId: String) = viewModelScope.launch {
        try {
            _state.value = ExploreDetailState(item = repo.byId(sourceId))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("ExploreDetailVM", "load failed for $sourceId", e)
        }
    }

    fun download() = viewModelScope.launch {
        val item = _state.value.item ?: return@launch
        _state.value = _state.value.copy(progress = 0f)
        val fileName = item.title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim().ifBlank { "artwork" } + ".jpg"
        downloader.save(item.printUrl, fileName) { pct -> _state.value = _state.value.copy(progress = pct) }
            .onSuccess { _state.value = _state.value.copy(progress = null, done = true) }
            .onFailure { e ->
                if (e is CancellationException) throw e
                _state.value = _state.value.copy(progress = null, done = false)
            }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ExploreDetailScreen(
    sourceId: String,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onBack: () -> Unit
) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: ExploreDetailViewModel = viewModel(
        factory = vmFactory { ExploreDetailViewModel(container.exploreRepository, container.mediaStoreDownloader) }
    )
    LaunchedEffect(sourceId) { vm.load(sourceId) }
    val s by vm.state.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current

    Column(
        Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = onBack,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) { Text("‹ 返回", color = c.accent, fontSize = 12.sp) }
            Spacer(Modifier.width(12.dp))
            Text("探索详情", color = c.muted, fontSize = 12.sp, letterSpacing = 2.sp)
        }
        Spacer(Modifier.height(16.dp))

        val item = s.item
        if (item != null) {
            // The id prefix is the only durable provenance on an ExploreItem
            // (the Room row stores no museum column); Museums knows every
            // prefix the mappers and collections.json actually emit.
            val museum = Museums.forId(item.id)
            val sharedPainting = Modifier.sharedArtworkModifier(
                sharedTransitionScope,
                animatedVisibilityScope,
                key = "explore-art-${item.id}"
            )
            // ExploreItem carries no canvas dimensions; start on a neutral
            // 4:3 card and tighten to the real ratio when Coil decodes it.
            var contentAspect by remember(item.id) { mutableFloatStateOf(4f / 3f) }
            val animatedAspect by animateFloatAsState(
                targetValue = contentAspect,
                animationSpec = tween(220),
                label = "exploreDetailAspect"
            )
            Box(Modifier.fillMaxWidth()) {
                GalleryLightPool(Modifier.matchParentSize())
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    PaintingMount(
                        // Match the source card's complete mounting instead of
                        // morphing a framed thumbnail into the bare canvas.
                        modifier = sharedPainting.fillMaxWidth(),
                        contentAspect = animatedAspect
                    ) {
                        ArtworkViewer(
                            item.imageUrl,
                            contentDescription = item.title,
                            modifier = Modifier.fillMaxSize(),
                            fill = true,
                            onAspect = { contentAspect = it }
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(item.title, color = c.ink, fontSize = 24.sp, fontFamily = GoogleSans, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(item.artist, color = c.muted, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            SectionHeader("馆藏信息", Museums.rightsForId(item.id))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(c.surface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailRow("来源", museum)
                DetailRow("分类", item.category)
                DetailRow("编号", item.id.substringAfter('-'))
            }
            Spacer(Modifier.height(18.dp))
            DownloadButton("高清原图", s.progress, s.done) { vm.download() }
        } else {
            EmptyState("该作品已不在当前缓存中，请返回重新加载")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val c = LocalThemeColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = c.muted, fontSize = 11.sp)
        Text(value, color = c.ink, fontSize = 12.sp)
    }
}
