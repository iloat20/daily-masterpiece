package com.dailymasterpiece.app.ui.explore
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailymasterpiece.app.R
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.Wing
import com.dailymasterpiece.app.ui.common.Wings
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
internal data class MuseumDoor( val wing: Wing, val cover: Int, val artist: String, val works: Int )
internal object MuseumDoors {
    // 准入不再看馆藏规模：只要馆里有画、能设门图，就进挂画墙门排。
    private val inventories = mapOf( ExploreRepository.SOURCE_CLEVELAND to 3_964, ExploreRepository.SOURCE_VA to 113_691, ExploreRepository.SOURCE_RIJKS to 5_338, ExploreRepository.SOURCE_GETTY to 6_600,
        ExploreRepository.SOURCE_MET to 61_322, ExploreRepository.SOURCE_TRETYAKOV to 1_763, ExploreRepository.SOURCE_DPM to 13_844, ExploreRepository.SOURCE_NGA to 2_916, ExploreRepository.SOURCE_NATIONALMUSEUM to 187,
        ExploreRepository.SOURCE_MIA to 3_018, ExploreRepository.SOURCE_SMK to 54_478, ExploreRepository.SOURCE_SI to 4_904, ExploreRepository.SOURCE_YALE to 70_000,
        ExploreRepository.SOURCE_STAEDEL to 697, ExploreRepository.SOURCE_NGL to 2_606, ExploreRepository.SOURCE_LOUVRE to 560, ExploreRepository.SOURCE_PUSHKIN to 55,
        ExploreRepository.SOURCE_WHITNEY to 2_626, ExploreRepository.SOURCE_PINAKOTHEK to 11_706, ExploreRepository.SOURCE_CAPODIMONTE to 66 )
    private val covers = mapOf( ExploreRepository.SOURCE_CLEVELAND to R.drawable.museum_cleveland, ExploreRepository.SOURCE_VA to R.drawable.museum_va, ExploreRepository.SOURCE_RIJKS to R.drawable.museum_rijks,
        ExploreRepository.SOURCE_GETTY to R.drawable.museum_getty, ExploreRepository.SOURCE_MET to R.drawable.museum_met, ExploreRepository.SOURCE_TRETYAKOV to R.drawable.museum_tretyakov,
        ExploreRepository.SOURCE_DPM to R.drawable.museum_dpm, ExploreRepository.SOURCE_NGA to R.drawable.museum_nga, ExploreRepository.SOURCE_NATIONALMUSEUM to R.drawable.museum_nationalmuseum,
        ExploreRepository.SOURCE_MIA to R.drawable.museum_mia, ExploreRepository.SOURCE_SMK to R.drawable.museum_smk, ExploreRepository.SOURCE_SI to R.drawable.museum_si,
        ExploreRepository.SOURCE_YALE to R.drawable.museum_yale, ExploreRepository.SOURCE_STAEDEL to R.drawable.museum_staedel,
        ExploreRepository.SOURCE_NGL to R.drawable.museum_ngl, ExploreRepository.SOURCE_LOUVRE to R.drawable.museum_louvre, ExploreRepository.SOURCE_PUSHKIN to R.drawable.museum_pushkin,
        ExploreRepository.SOURCE_WHITNEY to R.drawable.museum_whitney, ExploreRepository.SOURCE_PINAKOTHEK to R.drawable.museum_pinakothek, ExploreRepository.SOURCE_CAPODIMONTE to R.drawable.museum_capodimonte )
    private val artists = mapOf( ExploreRepository.SOURCE_CLEVELAND to "Lucas Cranach the Elder", ExploreRepository.SOURCE_VA to "Utagawa Hiroshige", ExploreRepository.SOURCE_RIJKS to "Johannes Vermeer",
        ExploreRepository.SOURCE_GETTY to "Vincent van Gogh", ExploreRepository.SOURCE_MET to "Katsushika Hokusai", ExploreRepository.SOURCE_TRETYAKOV to "Ivan Shishkin", ExploreRepository.SOURCE_DPM to "郎世宁",
        ExploreRepository.SOURCE_NGA to "Duccio di Buoninsegna", ExploreRepository.SOURCE_NATIONALMUSEUM to "Johan Christian Dahl", ExploreRepository.SOURCE_MIA to "Armand Guillaumin",
        ExploreRepository.SOURCE_SMK to "Vilhelm Hammershøi", ExploreRepository.SOURCE_SI to "Thomas Moran", ExploreRepository.SOURCE_YALE to "J. M. W. Turner",
        ExploreRepository.SOURCE_STAEDEL to "Arnold Böcklin", ExploreRepository.SOURCE_NGL to "Vincent van Gogh", ExploreRepository.SOURCE_LOUVRE to "Peter Paul Rubens",
        ExploreRepository.SOURCE_PUSHKIN to "Claude Monet", ExploreRepository.SOURCE_WHITNEY to "Edward Hopper", ExploreRepository.SOURCE_PINAKOTHEK to "Albrecht Dürer", ExploreRepository.SOURCE_CAPODIMONTE to "Titian" )
    val all: List<MuseumDoor> by lazy {
        Wings.all.mapNotNull { wing ->
            val cover = covers[wing.key] ?: return@mapNotNull null
            val artist = artists[wing.key] ?: return@mapNotNull null
            val works = inventories[wing.key] ?: return@mapNotNull null
            MuseumDoor(wing, cover, artist, works) } }
    /** 只有未配置 Key 的史密森尼会藏门；其余注册的馆全部可见，与馆藏件数无关。 */
    fun visible(siConfigured: Boolean): List<MuseumDoor> =
        all.filter { it.wing.key != ExploreRepository.SOURCE_SI || siConfigured } }
/**
 * 博物馆门：每家馆一扇「门洞」，画作装裱在上、馆名在下。
 * 选中态仍是墨色底（既有约定），但底栏从整块 surface 改成一条窄的墨色标签。
 */
@Composable
internal fun MuseumRail( selected: String, onSelect: (String) -> Unit, siConfigured: Boolean, modifier: Modifier = Modifier
) {
    val c = LocalThemeColors.current
    val doors = remember(siConfigured) { MuseumDoors.visible(siConfigured) }
    val listState = rememberLazyListState()
    LaunchedEffect(selected, doors) {
        val index = doors.indexOfFirst { it.wing.key == selected }
        if (index >= 0) listState.animateScrollToItem(index) }
    Column(modifier.fillMaxWidth()) {
        Row( Modifier.fillMaxWidth().padding(start = 1.dp, end = 1.dp), verticalAlignment = Alignment.Bottom
        ) {
            Text( "博物馆", color = c.ink, style = GalleryType.section )
            Spacer(Modifier.weight(1f))
            Text(
                "${doors.size} 家馆藏 · 左右滑动", color = c.muted, style = GalleryType.footnote
            ) }
        Spacer(Modifier.height(14.dp))
        LazyRow( state = listState, modifier = Modifier.fillMaxWidth().height(132.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(doors, key = { it.wing.key }) { door ->
                MuseumDoorCard( door = door, selected = door.wing.key == selected,
                    onClick = { onSelect(door.wing.key) }
                ) } } } }
@Composable
private fun MuseumDoorCard( door: MuseumDoor, selected: Boolean, onClick: () -> Unit
) {
    val c = LocalThemeColors.current
    val shape = RoundedCornerShape(2.dp)
    Column( Modifier.width(126.dp).fillMaxHeight().clip(shape).selectable( selected = selected, role = Role.Tab, onClick = onClick )
    ) {
        Box( Modifier.fillMaxWidth().weight(1f).background(c.matBoard).border(1.dp, c.frame.copy(alpha = 0.5f)).padding(5.dp)
        ) {
            Image( painter = painterResource(door.cover), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
            ) }
        Spacer(Modifier.height(8.dp))
        // 选中态沿用既有约定：墨色底 + 朱红小印；只是这块底收成一条窄标签，不再吞掉整张卡。
        Column( Modifier.fillMaxWidth().clip(shape).background(if (selected) c.ink else Color.Transparent).padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected) {
                    Box( Modifier.size(4.dp).clip(CircleShape).background(c.seal) )
                    Spacer(Modifier.width(6.dp)) }
                Text( door.wing.name, color = if (selected) c.wall else c.ink, fontSize = 11.sp, fontFamily = GoogleSans, letterSpacing = 0.8.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                ) }
            Spacer(Modifier.height(2.dp))
            Text( door.artist, color = if (selected) c.wall.copy(alpha = 0.7f) else c.muted, style = GalleryType.footnote, maxLines = 1, overflow = TextOverflow.Ellipsis
            ) } } }
