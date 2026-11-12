package com.dailymasterpiece.app.ui.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.today.TodayViewModel
import com.dailymasterpiece.app.ui.vmFactory

@Composable
fun TimelineScreen(todayVm: TodayViewModel, onJump: () -> Unit) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: TimelineViewModel = viewModel(factory = vmFactory { TimelineViewModel(container.dailyRepository) })
    val s by vm.state.collectAsState()
    val today by todayVm.state.collectAsState()
    val c = LocalThemeColors.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("时间线", color = c.accent, fontSize = 20.sp, fontFamily = FontFamily.Serif)
            if (today.epochDay != container.dailyRepository.todayEpochDay()) {
                TextButton(onClick = { todayVm.resetToday(); onJump() }) { Text("回到今天", color = c.accent, fontSize = 11.sp) }
            }
        }
        Spacer(Modifier.height(10.dp))
        // Calendar strip: last 7 days (index 0 = today)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            s.days.forEach { cell ->
                val selected = cell.epochDay == today.epochDay
                TextButton(
                    onClick = { todayVm.jumpTo(cell.epochDay); onJump() },
                    modifier = Modifier.weight(1f)
                        .border(1.dp, if (selected) c.accent else c.muted.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .background(if (selected) c.surface else c.wall)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(cell.weekday, color = c.muted, fontSize = 9.sp)
                        Text(cell.dayNum.toString(), color = c.ink, fontSize = 14.sp)
                        Box(
                            Modifier.size(4.dp).clip(RoundedCornerShape(2.dp))
                                .background(if (s.read.contains(cell.epochDay)) c.accent else c.wall)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Past entries
        s.days.forEach { cell ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = CommonsImage.displayUrl(cell.commonsUrl, 120),
                    contentDescription = cell.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(7.dp)).border(1.dp, c.muted.copy(alpha = 0.3f), RoundedCornerShape(7.dp))
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("第 ${cell.issue} 期", color = c.muted, fontSize = 10.sp)
                    Text(cell.title, color = c.ink, fontSize = 14.sp, fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(cell.artist, color = c.muted, fontSize = 11.sp)
                }
                Box(
                    Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (s.read.contains(cell.epochDay)) c.accent else c.wall)
                )
                TextButton(onClick = { todayVm.jumpTo(cell.epochDay); onJump() }) { Text("查看", color = c.accent, fontSize = 12.sp) }
            }
        }
    }
}
