package com.dailymasterpiece.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import com.dailymasterpiece.app.ui.common.DownloadButton
import com.dailymasterpiece.app.ui.common.PaintingFrame
import com.dailymasterpiece.app.ui.common.PoemCard
import com.dailymasterpiece.app.ui.theme.LocalAppTheme
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.vmFactory

@Composable
fun DetailScreen(id: Int, onBack: () -> Unit) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: DetailViewModel = viewModel(
        factory = vmFactory {
            DetailViewModel(
                RoomPaintingSource(container.db.paintingDao()),
                RoomPoemSource(container.db.poemDao()),
                container.artworkRepository
            )
        }
    )
    LaunchedEffect(id) { vm.load(id) }
    val s by vm.state.collectAsState()
    val c = LocalThemeColors.current
    val theme = LocalAppTheme.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack, contentPadding = PaddingValues(6.dp, 2.dp)) { Text("‹ 返回") }
            Spacer(Modifier.width(10.dp))
            Text("画作详情", color = c.muted, fontSize = 12.sp)
        }
        val p = s.painting
        if (p != null) {
            PaintingFrame(p.commonsUrl, height = 200, modifier = Modifier.padding(vertical = 10.dp))
            Text(p.title, color = c.ink, fontSize = 20.sp, fontFamily = FontFamily.Serif)
            Text(p.titleEn, color = c.muted, fontSize = 11.sp, fontStyle = FontStyle.Italic)
            Spacer(Modifier.height(10.dp))
            MetaRow("作者", p.artist)
            MetaRow("年代", p.year)
            MetaRow("材质", p.medium)
            MetaRow("尺寸", p.size)
            MetaRow("馆藏", p.museum)
            MetaRow("编号", if (p.accession.isNotEmpty()) p.accession else p.department)
            Spacer(Modifier.height(10.dp))
            Text(p.description, color = c.muted, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            DownloadButton("${p.imageWidth} × ${p.imageHeight}", s.progress, s.done) { vm.download(p.id) }
            s.poem?.let {
                Spacer(Modifier.height(10.dp))
                PoemCard(it, theme, showNote = true)
            }
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    val c = LocalThemeColors.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = c.muted, fontSize = 11.sp)
        Text(value, color = c.ink, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp))
    }
}
