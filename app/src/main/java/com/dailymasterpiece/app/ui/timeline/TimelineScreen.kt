package com.dailymasterpiece.app.ui.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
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
import com.dailymasterpiece.app.ui.common.LoadingState
import com.dailymasterpiece.app.ui.common.SectionHeader
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.today.TodayViewModel
import com.dailymasterpiece.app.ui.vmFactory

/**
 * The wall of the previous seven days, laid out like an exhibition record:
 * a plain calendar strip, then a catalogue list where each entry hangs its
 * thumbnail in a miniature of the main frame. No read markers — the gallery
 * does not grade the visitor.
 */
@Composable
fun TimelineScreen(todayVm: TodayViewModel, onJump: () -> Unit) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: TimelineViewModel = viewModel(factory = vmFactory { TimelineViewModel(container.dailyRepository) })
    val s by vm.state.collectAsStateWithLifecycle()
    val today by todayVm.state.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current

    Column(
        Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionHeader("时间线", "近七日的展出记录")
            if (today.epochDay != container.dailyRepository.todayEpochDay()) {
                TextButton(onClick = { todayVm.resetToday(); onJump() }) {
                    Text("回到今天", color = c.accent, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            s.days.forEach { cell ->
                DayChip(
                    weekday = cell.weekday,
                    dayNum = cell.dayNum,
                    selected = cell.epochDay == today.epochDay,
                    onClick = { todayVm.jumpTo(cell.epochDay); onJump() },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        if (s.days.isEmpty()) {
            when {
                s.loading -> LoadingState()
                s.error != null -> EmptyState(s.error!!, actionLabel = "重试", onAction = { vm.refresh() })
                else -> EmptyState("还没有可回溯的展出记录")
            }
        } else {
            s.days.forEachIndexed { index, cell ->
                if (index > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.ink.copy(alpha = 0.08f)))
                }
                HistoryRow(
                    dateLabel = "${cell.weekday} ${cell.dayNum} 日",
                    title = cell.title,
                    artist = cell.artist,
                    url = cell.commonsUrl,
                    onOpen = { todayVm.jumpTo(cell.epochDay); onJump() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** Calendar strip: square tabs, the selected day printed ink-on-inverse. */
@Composable
private fun DayChip(
    weekday: String,
    dayNum: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalThemeColors.current
    Column(
        modifier.clip(RoundedCornerShape(3.dp))
            .background(if (selected) c.ink else c.surface)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(weekday, color = if (selected) c.surface else c.muted, fontSize = 9.sp)
        Spacer(Modifier.height(3.dp))
        Text(
            dayNum.toString(), color = if (selected) c.surface else c.ink,
            fontSize = 16.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Catalogue entry: the thumbnail mounts in a miniature of the main frame
 * (moulding line, paper mat), the facts stack as on a label, the whole row
 * opens the day. Hairlines separate entries instead of card borders.
 */
@Composable
private fun HistoryRow(
    dateLabel: String,
    title: String,
    artist: String,
    url: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalThemeColors.current
    Row(
        modifier.clickable(onClick = onOpen).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Miniature mounting: moulding, mat, then the picture.
        Box(
            Modifier.size(58.dp).background(c.frame)
                .border(1.dp, Color.Black.copy(alpha = 0.28f), RectangleShape)
        ) {
            Box(Modifier.matchParentSize().padding(4.dp).background(c.matBoard)) {
                Box(Modifier.matchParentSize().border(1.dp, Color.Black.copy(alpha = 0.14f), RectangleShape)) {
                    AsyncImage(
                        // displayUrl() only scales Commons; IIIF / SI / Mia
                        // thumbnails need sizedUrl() or a 58dp tile decodes 800px.
                        model = CommonsImage.sizedUrl(url, 160),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(dateLabel, color = c.muted, fontSize = 9.sp, letterSpacing = 1.sp)
            Spacer(Modifier.height(3.dp))
            Text(title, color = c.ink, fontSize = 14.sp, fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(artist, color = c.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, "查看当天", tint = c.muted, modifier = Modifier.size(14.dp))
    }
}
