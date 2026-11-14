package com.dailymasterpiece.app.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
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
import com.dailymasterpiece.app.ui.common.ArtworkViewer
import com.dailymasterpiece.app.ui.common.DownloadButton
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.SectionHeader
import com.dailymasterpiece.app.ui.common.galleryBrush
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

@Composable
fun ExploreDetailScreen(sourceId: String, onBack: () -> Unit) {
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
            OutlinedButton(
                onClick = onBack, shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) { Text("‹ 返回", color = c.accent, fontSize = 12.sp) }
            Spacer(Modifier.width(12.dp))
            Text("探索详情", color = c.muted, fontSize = 12.sp, letterSpacing = 2.sp)
        }
        Spacer(Modifier.height(16.dp))

        val item = s.item
        if (item != null) {
            // Cleveland ids carry no source prefix (bare numbers); every other
            // source prefixes its id ("met-436535", "mia-10436", …).
            val sourceCode = if (item.id.contains('-')) item.id.substringBefore('-') else "cleveland"
            val museum = when (sourceCode) {
                "met" -> "大都会艺术博物馆"
                "va" -> "维多利亚与阿尔伯特博物馆"
                "rijks" -> "荷兰国立博物馆"
                "getty" -> "盖蒂博物馆"
                "smk" -> "丹麦国家美术馆"
                "dpm" -> "故宫博物院"
                "nga" -> "国家美术馆（华盛顿）"
                "si" -> "史密森尼美国艺术博物馆"
                "mia" -> "明尼阿波利斯艺术学院"
                "tretyakov" -> "特列季亚科夫画廊"
                "yale" -> "耶鲁大学博物馆"
                else -> "克利夫兰艺术博物馆"
            }
            ArtworkViewer(item.imageUrl, height = 300, contentDescription = item.title)
            Spacer(Modifier.height(18.dp))
            Text(item.title, color = c.ink, fontSize = 24.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(item.artist, color = c.muted, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            SectionHeader("馆藏信息", "开放数据 · 公共领域")
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(c.surface)
                    .border(1.dp, c.matte.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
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
