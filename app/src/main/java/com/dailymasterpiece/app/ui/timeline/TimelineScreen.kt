package com.dailymasterpiece.app.ui.timeline
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.Hairline
import com.dailymasterpiece.app.ui.common.LoadingState
import com.dailymasterpiece.app.ui.common.LocalGalleryWidth
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.common.pagePadding
import com.dailymasterpiece.app.ui.common.readingMaxWidth
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.today.TodayViewModel
import com.dailymasterpiece.app.ui.vmFactory
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
/** 画作槽位：横向较宽，风景画能铺满，不看日期先看画。 */
private val ART_WIDTH = 132.dp
private val ART_HEIGHT = 96.dp
/**
 * 时间线：按月分组的一串画作。
 *
 * 2026-12-05 第三版：顶部日历条和左侧日期轨都砍掉了。两套日期互相打架，
 * 一行里最显眼的又是数字，画反而成了缩略图。现在日期退成题名上方的一行小字，
 * 画放到 124×92 的位置，题名与作者在右——眼睛先落在画上，再读到是哪一天。
 */
@Composable
fun TimelineScreen(todayVm: TodayViewModel, onJump: () -> Unit, onOpenDetail: (Int) -> Unit) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: TimelineViewModel = viewModel(
        factory = vmFactory { TimelineViewModel(container.dailyRepository, container.favorites) } )
    val s by vm.state.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val today by todayVm.state.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current
    val width = LocalGalleryWidth.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // 从详情 / 今日页返回时重新读一遍 history：已读点是 Room 里的历史，不是本地快照。
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refresh() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) } }
    val todayEpoch = container.dailyRepository.todayEpochDay()
    val rows = remember(s.days, todayEpoch) {
        val out = mutableListOf<Chrono>()
        var month = 0
        s.days.forEach { cell ->
            val date = LocalDate.ofEpochDay(cell.epochDay)
            if (date.monthValue != month) {
                month = date.monthValue
                out += Chrono.Month(date.month.getDisplayName(TextStyle.FULL, Locale.CHINA), date.year) }
            out += Chrono.Entry(cell, cell.epochDay == todayEpoch) }
        out }
    Box(Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))) {
        Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = width.readingMaxWidth).fillMaxSize()
                .padding(horizontal = width.pagePadding, vertical = 24.dp)
        ) {
            if (today.epochDay != todayEpoch) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { todayVm.resetToday(); onJump() }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Text("回到今天", color = c.accent, style = GalleryType.action) } }
                Spacer(Modifier.height(12.dp)) }
            if (saved.isNotEmpty()) {
                SectionLine("收藏", "${saved.size} 件")
                Spacer(Modifier.height(14.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(saved, key = { it.painting.id }) { item ->
                        SavedPlate( title = item.painting.title, artist = item.painting.artist, url = item.painting.commonsUrl,
                            onClick = { onOpenDetail(item.painting.id) } ) } }
                Spacer(Modifier.height(26.dp)) }
            if (s.days.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    when {
                        s.loading -> LoadingState()
                        s.error != null -> EmptyState(s.error!!, actionLabel = "重试", onAction = { vm.refresh() })
                        else -> EmptyState("还没有可回溯的展出记录") } }
            } else {
                LazyColumn( Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    items(rows, key = { row ->
                        when (row) {
                            is Chrono.Month -> "m-${row.year}-${row.label}"
                            is Chrono.Entry -> "d-${row.cell.epochDay}" } }
                    ) { row ->
                        when (row) {
                            is Chrono.Month -> MonthHeader(row.label, row.year)
                            is Chrono.Entry -> ArtworkEntry(
                                cell = row.cell,
                                isToday = row.isToday,
                                read = row.cell.epochDay in s.read,
                                onClick = { todayVm.jumpTo(row.cell.epochDay); onJump() }
                            ) } } } } } } }
private sealed interface Chrono {
    data class Month(val label: String, val year: Int) : Chrono
    data class Entry(val cell: DayCell, val isToday: Boolean) : Chrono
}
/** 章节：宽字距标题 + 右侧读数 + 一条发丝线，与设置页同一套 Section 语法。 */
@Composable
private fun SectionLine(title: String, trailing: String) {
    val c = LocalThemeColors.current
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = c.ink, style = GalleryType.section)
            Spacer(Modifier.weight(1f))
            Text(trailing, color = c.muted, style = GalleryType.footnote) }
        Hairline() } }
/** 月份头：一个小标签，只负责把节奏切开。 */
@Composable
private fun MonthHeader(label: String, year: Int) {
    val c = LocalThemeColors.current
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 9.dp), verticalAlignment = Alignment.Bottom) {
            Text(label, color = c.ink, style = GalleryType.label)
            Spacer(Modifier.width(8.dp))
            Text(year.toString(), color = c.muted, style = GalleryType.footnote) }
        Hairline() } }
/**
 * 一条记录：画在左、信息在右。
 * 日期缩成题名上方的一行小字（「12月5日 · 周六」），今天用铜色，其余是灰的；
 * 看过的那天在日期前留一枚 2dp 小点，不打扰画面。
 */
@Composable
private fun ArtworkEntry( cell: DayCell, isToday: Boolean, read: Boolean, onClick: () -> Unit ) {
    val c = LocalThemeColors.current
    val date = LocalDate.ofEpochDay(cell.epochDay)
    val dateLabel = buildString {
        append(date.monthValue).append("月").append(cell.dayNum).append("日")
        append("  ·  ").append(cell.weekday) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(ART_WIDTH).height(ART_HEIGHT)) {
            AsyncImage( model = CommonsImage.sizedUrl(cell.commonsUrl, 420), contentDescription = cell.title,
                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize() ) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (read) {
                    Box(Modifier.size(3.dp).background(c.accent.copy(alpha = 0.55f), CircleShape))
                    Spacer(Modifier.width(6.dp)) }
                Text( dateLabel, color = if (isToday) c.accent else c.muted, style = GalleryType.footnote ) }
            Spacer(Modifier.height(7.dp))
            Text( cell.title, color = c.ink, style = GalleryType.item, maxLines = 2, overflow = TextOverflow.Ellipsis )
            Spacer(Modifier.height(5.dp))
            Text( cell.artist, color = c.muted, style = GalleryType.artist, maxLines = 1, overflow = TextOverflow.Ellipsis ) } } }
/** 收藏：不垫黑卡纸，画按原比例悬在墙上，标题在下。 */
@Composable
private fun SavedPlate( title: String, artist: String, url: String, onClick: () -> Unit
) {
    val c = LocalThemeColors.current
    Column(Modifier.width(86.dp).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(108.dp)) {
            AsyncImage( model = CommonsImage.sizedUrl(url, 320), contentDescription = title, contentScale = ContentScale.Fit, modifier = Modifier.matchParentSize()
            ) }
        Spacer(Modifier.height(9.dp))
        Text( title, color = c.ink, style = GalleryType.fact, maxLines = 1, overflow = TextOverflow.Ellipsis )
        Spacer(Modifier.height(2.dp))
        Text( artist, color = c.muted, style = GalleryType.footnote, maxLines = 1, overflow = TextOverflow.Ellipsis
        ) } }
