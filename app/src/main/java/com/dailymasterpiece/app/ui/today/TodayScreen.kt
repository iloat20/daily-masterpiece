package com.dailymasterpiece.app.ui.today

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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailymasterpiece.app.ui.common.DownloadButton
import com.dailymasterpiece.app.ui.common.MuseumLabel
import com.dailymasterpiece.app.ui.common.PaintingFrame
import com.dailymasterpiece.app.ui.common.PoemCard
import com.dailymasterpiece.app.ui.theme.LocalAppTheme
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

@Composable
fun TodayScreen(vm: TodayViewModel, onOpenDetail: (Int) -> Unit) {
    val s by vm.state.collectAsState()
    val c = LocalThemeColors.current
    val theme = LocalAppTheme.current
    LaunchedEffect(s.epochDay) { vm.markViewed() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("每日名画", color = c.accent, fontSize = 20.sp, fontFamily = FontFamily.Serif)
            Text("第 ${s.issue} 期 / 365", color = c.muted, fontSize = 11.sp)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(s.dateLabel, color = c.muted, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.canForward) {
                    TextButton(onClick = { vm.resetToday() }) { Text("回到今天", color = c.accent, fontSize = 11.sp) }
                }
                OutlinedButton(onClick = { vm.shiftDay(-1) }, contentPadding = PaddingValues(8.dp)) { Text("‹") }
                Spacer(Modifier.width(4.dp))
                OutlinedButton(onClick = { vm.shiftDay(1) }, enabled = s.canForward, contentPadding = PaddingValues(8.dp)) { Text("›") }
            }
        }
        val p = s.painting
        val poem = s.poem
        if (p != null && poem != null) {
            PaintingFrame(p.commonsUrl, modifier = Modifier.padding(vertical = 10.dp))
            MuseumLabel(p) { onOpenDetail(p.id) }
            Spacer(Modifier.height(8.dp))
            PoemCard(poem, theme)
            Spacer(Modifier.height(8.dp))
            DownloadButton("${p.imageWidth} × ${p.imageHeight}", null, false) { onOpenDetail(p.id) }
        }
    }
}
