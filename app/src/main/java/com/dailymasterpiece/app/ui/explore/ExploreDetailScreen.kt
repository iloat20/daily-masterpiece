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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.repo.Downloader
import com.dailymasterpiece.app.data.repo.ExploreItem
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.DownloadButton
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.vmFactory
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

    fun load(sourceId: String) = viewModelScope.launch { _state.value = ExploreDetailState(item = repo.byId(sourceId)) }

    fun download() = viewModelScope.launch {
        val item = _state.value.item ?: return@launch
        _state.value = _state.value.copy(progress = 0f)
        downloader.save(item.printUrl, "${item.title}.jpg") { pct -> _state.value = _state.value.copy(progress = pct) }
            .onSuccess { _state.value = _state.value.copy(progress = null, done = true) }
            .onFailure { _state.value = _state.value.copy(progress = null, done = false) }
    }
}

@Composable
fun ExploreDetailScreen(sourceId: String, onBack: () -> Unit) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: ExploreDetailViewModel = viewModel(
        factory = vmFactory { ExploreDetailViewModel(container.exploreRepository, container.mediaStoreDownloader) }
    )
    LaunchedEffect(sourceId) { vm.load(sourceId) }
    val s by vm.state.collectAsState()
    val c = LocalThemeColors.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack, contentPadding = PaddingValues(6.dp, 2.dp)) { Text("‹ 返回") }
            Spacer(Modifier.width(10.dp))
            Text("探索详情", color = c.muted, fontSize = 12.sp)
        }
        val item = s.item
        if (item != null) {
            AsyncImage(
                model = item.imageUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(240.dp).padding(vertical = 10.dp)
                    .clip(RoundedCornerShape(6.dp)).border(2.dp, c.matte, RoundedCornerShape(6.dp)).background(c.frame)
            )
            Text(item.title, color = c.ink, fontSize = 20.sp, fontFamily = FontFamily.Serif)
            Spacer(Modifier.height(4.dp))
            Text(item.artist, color = c.ink, fontSize = 13.sp)
            Text(item.category, color = c.accent, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
            DownloadButton("高清原图", s.progress, s.done) { vm.download() }
        } else {
            Text("内容已失效，请返回重新加载", color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 24.dp))
        }
    }
}
