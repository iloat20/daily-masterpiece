package com.dailymasterpiece.app.ui.detail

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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import androidx.compose.foundation.clickable
import com.dailymasterpiece.app.domain.Discovery
import com.dailymasterpiece.app.ui.common.ArtworkViewer
import com.dailymasterpiece.app.ui.common.Wings
import com.dailymasterpiece.app.ui.common.DownloadButton
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.PoemCard
import com.dailymasterpiece.app.ui.common.SourceBadge
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.common.institutionShortName
import com.dailymasterpiece.app.ui.theme.LocalAppTheme
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.vmFactory

@Composable
fun DetailScreen(
    id: Int,
    onBack: () -> Unit,
    onOpenExplore: (source: String, query: String, category: String) -> Unit = { _, _, _ -> }
) {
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
    val s by vm.state.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current
    val theme = LocalAppTheme.current

    Column(
        Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                Text("‹ 返回", color = c.accent, fontSize = 12.sp)
            }
            Spacer(Modifier.width(12.dp))
            Text("作品详情", color = c.muted, fontSize = 12.sp, letterSpacing = 2.sp)
        }
        Spacer(Modifier.height(16.dp))

        val p = s.painting
        if (p != null) {
            // Where this painting's labels can lead: the wing that holds the
            // museum, and the artist spelling the museum APIs index (the
            // Chinese name is a local transliteration they never match).
            val wing = Wings.of(p.museum)
            val artistQuery = Discovery.artistQuery(p.artist, p.artistEn)
            ArtworkViewer(p.commonsUrl, height = 380, contentDescription = p.title)
            Spacer(Modifier.height(18.dp))
            Text(p.title, color = c.ink, fontSize = 26.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            Text(p.titleEn, color = c.muted, fontSize = 12.sp, fontStyle = FontStyle.Italic)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SourceBadge(institutionShortName(p.museum))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (wing != null) "${p.category} ›" else p.category,
                    color = c.accent,
                    fontSize = 10.sp,
                    modifier = if (wing != null) {
                        Modifier.clip(RoundedCornerShape(4.dp))
                            .clickable { onOpenExplore(wing.key, "", p.category) }
                            .padding(2.dp)
                    } else {
                        Modifier
                    }
                )
            }
            Spacer(Modifier.height(16.dp))

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(c.surface)
                    .border(1.dp, c.matte.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetaRow(
                    "作者", p.artist,
                    // Rijks only filters its browse pool, so an artist link
                    // there would almost always land on an empty hall.
                    onClick = if (wing != null && wing.searchable && artistQuery != null) {
                        { onOpenExplore(wing.key, artistQuery, "全部") }
                    } else {
                        null
                    }
                )
                MetaRow("年代", p.year)
                MetaRow("材质", p.medium)
                if (p.size.isNotBlank()) MetaRow("尺寸", p.size)
                MetaRow(
                    "馆藏", p.museum,
                    onClick = if (wing != null) {
                        { onOpenExplore(wing.key, "", "全部") }
                    } else {
                        null
                    }
                )
                MetaRow("编号", if (p.accession.isNotEmpty()) p.accession else p.department)
            }
            Spacer(Modifier.height(14.dp))
            Text(p.description, color = c.muted, fontSize = 12.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(18.dp))
            DownloadButton("${p.imageWidth} × ${p.imageHeight}", s.progress, s.done) { vm.download(p.id) }
            s.poem?.let {
                Spacer(Modifier.height(14.dp))
                PoemCard(it, theme, showNote = true)
            }
        } else {
            EmptyState("未找到该作品，请返回重试")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MetaRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    val c = LocalThemeColors.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = if (onClick != null) 2.dp else 0.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = c.muted, fontSize = 11.sp)
        // Accent colour plus a chevron is the only affordance the row needs:
        // the value itself is the link, exactly like a wall label's cross-reference.
        Text(
            if (onClick != null) "$value ›" else value,
            color = if (onClick != null) c.accent else c.ink,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 16.dp).weight(1f, fill = false),
            maxLines = 2
        )
    }
}
