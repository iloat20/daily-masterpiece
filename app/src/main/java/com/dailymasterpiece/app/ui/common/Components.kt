package com.dailymasterpiece.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

@Composable
fun PaintingFrame(url: String, modifier: Modifier = Modifier, height: Int = 200) {
    val c = LocalThemeColors.current
    Box(
        modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(4.dp))
            .border(2.dp, c.matte, RoundedCornerShape(4.dp))
            .background(c.frame)
    ) {
        AsyncImage(
            model = CommonsImage.displayUrl(url, 1080),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().padding(4.dp)
        )
    }
}

@Composable
fun MuseumLabel(p: Painting, onOpenDetail: () -> Unit) {
    val c = LocalThemeColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .border(1.dp, c.muted.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(p.category, color = c.accent, fontSize = 10.sp)
            Text(
                if (p.accession.isNotEmpty()) "馆藏编号 ${p.accession}" else p.department,
                color = c.muted, fontSize = 10.sp
            )
        }
        Text(p.title, color = c.ink, fontSize = 18.sp, fontFamily = FontFamily.Serif)
        Text("${p.artist} · ${p.year}", color = c.ink, fontSize = 13.sp)
        Text("${p.museum} 藏", color = c.muted, fontSize = 12.sp)
        Text(p.description, color = c.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        TextButton(onClick = onOpenDetail, contentPadding = PaddingValues(0.dp)) {
            Text("查看详情 ›", color = c.accent, fontSize = 12.sp)
        }
    }
}

@Composable
fun PoemCard(poem: Poem, theme: AppTheme, showNote: Boolean = false) {
    val c = LocalThemeColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .border(1.dp, c.muted.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("今日诗句", color = c.muted, fontSize = 10.sp)
            Text(
                poem.line, color = c.ink, fontSize = 15.sp, fontFamily = FontFamily.Serif,
                maxLines = if (showNote) 3 else 2, overflow = TextOverflow.Ellipsis
            )
            Text("${poem.dynasty} · ${poem.author}《${poem.title}》", color = c.accent, fontSize = 12.sp)
            if (showNote) Text(poem.appreciation, color = c.muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(4.dp)).background(c.seal),
            contentAlignment = Alignment.Center
        ) {
            Text("诗", color = Color(0xFFF6F1E4), fontSize = 16.sp, fontFamily = FontFamily.Serif)
        }
    }
}

@Composable
fun DownloadButton(res: String, progress: Float?, done: Boolean, onClick: () -> Unit) {
    val c = LocalThemeColors.current
    Button(
        onClick = onClick,
        enabled = progress == null,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
    ) {
        Text(
            when {
                done -> "已保存到相册"
                progress != null -> "下载中 ${(progress * 100).toInt()}%"
                else -> "下载原图 · $res"
            }
        )
    }
}
