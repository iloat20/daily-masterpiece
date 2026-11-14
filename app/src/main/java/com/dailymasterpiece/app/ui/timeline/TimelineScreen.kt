package com.dailymasterpiece.app.ui.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.SectionHeader
import com.dailymasterpiece.app.ui.common.galleryBrush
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

    Column(
        Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionHeader("时间线", "近七日 · 已读标记")
            if (today.epochDay != container.dailyRepository.todayEpochDay()) {
                TextButton(onClick = { todayVm.resetToday(); onJump() }) {
                    Text("回到今天", color = c.accent, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            s.days.forEach { cell ->
                DayChip(
                    weekday = cell.weekday,
                    dayNum = cell.dayNum,
                    selected = cell.epochDay == today.epochDay,
                    read = s.read.contains(cell.epochDay),
                    onClick = { todayVm.jumpTo(cell.epochDay); onJump() },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        if (s.days.isEmpty()) {
            EmptyState("还没有可回溯的馆藏记录")
        } else {
            s.days.forEach { cell ->
                HistoryRow(
                    issue = cell.issue,
                    title = cell.title,
                    artist = cell.artist,
                    url = cell.commonsUrl,
                    read = s.read.contains(cell.epochDay),
                    onOpen = { todayVm.jumpTo(cell.epochDay); onJump() }
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun DayChip(
    weekday: String,
    dayNum: Int,
    selected: Boolean,
    read: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalThemeColors.current
    Column(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(if (selected) c.accent else c.surface)
            .border(1.dp, if (selected) c.accent else c.matte.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(weekday, color = if (selected) c.onAccent else c.muted, fontSize = 9.sp)
        Text(
            dayNum.toString(), color = if (selected) c.onAccent else c.ink,
            fontSize = 16.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier.size(5.dp).clip(CircleShape)
                .background(if (read) c.seal else if (selected) c.onAccent.copy(alpha = 0.5f) else c.matte.copy(alpha = 0.4f))
        )
    }
}

@Composable
private fun HistoryRow(
    issue: Int,
    title: String,
    artist: String,
    url: String,
    read: Boolean,
    onOpen: () -> Unit
) {
    val c = LocalThemeColors.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .border(1.dp, c.matte.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = CommonsImage.displayUrl(url, 120),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(9.dp))
                .border(1.dp, c.matte.copy(alpha = 0.4f), RoundedCornerShape(9.dp))
                .background(c.frame)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("第 $issue 期", color = c.muted, fontSize = 9.sp, letterSpacing = 1.sp)
            Text(title, color = c.ink, fontSize = 14.sp, fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(artist, color = c.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(if (read) c.seal else c.matte.copy(alpha = 0.4f)))
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onOpen, contentPadding = PaddingValues(0.dp)) {
                Text("查看 ›", color = c.accent, fontSize = 11.sp)
            }
        }
    }
}
