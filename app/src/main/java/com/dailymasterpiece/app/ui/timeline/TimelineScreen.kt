package com.dailymasterpiece.app.ui.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.today.TodayViewModel
import com.dailymasterpiece.app.ui.vmFactory
import kotlin.math.roundToInt

private val CHIP_WIDTH = 44.dp
private val CHIP_GAP = 5.dp

/**
 * The wall of the previous thirty days, laid out like an exhibition record:
 * a calendar strip that scrolls sideways, then a catalogue list where each
 * entry hangs its thumbnail in a miniature of the main frame. No read markers
 * — the gallery does not grade the visitor.
 */
@Composable
fun TimelineScreen(todayVm: TodayViewModel, onJump: () -> Unit, onOpenDetail: (Int) -> Unit) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: TimelineViewModel = viewModel(
        factory = vmFactory { TimelineViewModel(container.dailyRepository, container.favorites) }
    )
    val s by vm.state.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val today by todayVm.state.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current

    Column(
        Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        if (today.epochDay != container.dailyRepository.todayEpochDay()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { todayVm.resetToday(); onJump() }) {
                    Text("回到今天", color = c.accent, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // The reader's own wall sits above the calendar: it is the only part of
        // this page they built themselves, and it stays empty until they do.
        if (saved.isNotEmpty()) {
            Text(
                "收藏 · ${saved.size}",
                color = c.muted, fontSize = 9.sp, letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(saved, key = { it.painting.id }) { item ->
                    SavedPlate(
                        title = item.painting.title,
                        artist = item.painting.artist,
                        url = item.painting.commonsUrl,
                        onClick = { onOpenDetail(item.painting.id) }
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        // Thirty chips cannot share one row, so the strip runs sideways and
        // brings the day being viewed back into sight on return.
        val strip = rememberScrollState()
        val selected = s.days.indexOfFirst { it.epochDay == today.epochDay }
        val pitchPx = with(LocalDensity.current) { (CHIP_WIDTH + CHIP_GAP).toPx() }
        LaunchedEffect(selected, s.days.size) {
            if (selected > 0) strip.animateScrollTo((selected * pitchPx).roundToInt())
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(strip),
            horizontalArrangement = Arrangement.spacedBy(CHIP_GAP)
        ) {
            s.days.forEach { cell ->
                DayChip(
                    weekday = cell.weekday,
                    dayNum = cell.dayNum,
                    selected = cell.epochDay == today.epochDay,
                    onClick = { todayVm.jumpTo(cell.epochDay); onJump() },
                    modifier = Modifier.width(CHIP_WIDTH)
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        if (s.days.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when {
                    s.loading -> LoadingState()
                    s.error != null -> EmptyState(s.error!!, actionLabel = "重试", onAction = { vm.refresh() })
                    else -> EmptyState("还没有可回溯的展出记录")
                }
            }
        } else {
            // Lazy: thirty eager thumbnails would all decode at once on open.
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                itemsIndexed(s.days, key = { _, cell -> cell.epochDay }) { index, cell ->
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
        }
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
 * A saved painting on the reader's wall: the same miniature mounting as a
 * catalogue row, one line of title and one of artist beneath it. Sized to
 * about a third of a phone width so four or five are visible at once.
 */
@Composable
private fun SavedPlate(
    title: String,
    artist: String,
    url: String,
    onClick: () -> Unit
) {
    val c = LocalThemeColors.current
    Column(Modifier.width(78.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.size(78.dp).background(c.frame)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RectangleShape)
        ) {
            Box(Modifier.matchParentSize().padding(4.dp).background(c.matBoard)) {
                Box(Modifier.matchParentSize().border(1.dp, Color.White.copy(alpha = 0.10f), RectangleShape)) {
                    AsyncImage(
                        model = CommonsImage.sizedUrl(url, 200),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            title, color = c.ink, fontSize = 9.5.sp, fontFamily = FontFamily.Serif,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(
            artist, color = c.muted, fontSize = 8.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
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
                .border(1.dp, Color.White.copy(alpha = 0.08f), RectangleShape)
        ) {
            Box(Modifier.matchParentSize().padding(4.dp).background(c.matBoard)) {
                Box(Modifier.matchParentSize().border(1.dp, Color.White.copy(alpha = 0.10f), RectangleShape)) {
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