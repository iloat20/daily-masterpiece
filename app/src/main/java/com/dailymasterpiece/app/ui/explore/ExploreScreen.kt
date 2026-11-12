package com.dailymasterpiece.app.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.vmFactory

private val CATS = listOf("全部", "油画", "版画", "中国画", "其他")

@Composable
fun ExploreScreen(onOpenDetail: (String) -> Unit) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: ExploreViewModel = viewModel(factory = vmFactory { ExploreViewModel(container.exploreRepository) })
    val s by vm.state.collectAsState()
    val c = LocalThemeColors.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("探索", color = c.accent, fontSize = 20.sp, fontFamily = FontFamily.Serif)
            Text("Cleveland 开放 API · 实时", color = c.muted, fontSize = 11.sp)
        }
        OutlinedTextField(
            value = s.query,
            onValueChange = vm::setQuery,
            placeholder = { Text("搜索作品 / 艺术家…", color = c.muted, fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surface,
                focusedTextColor = c.ink,
                unfocusedTextColor = c.ink
            )
        )
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CATS.forEach { cat ->
                val on = cat == s.category
                TextButton(
                    onClick = { vm.setCategory(cat) },
                    modifier = Modifier.border(1.dp, if (on) c.accent else c.muted.copy(alpha = 0.3f), RoundedCornerShape(999.dp))
                        .background(if (on) c.accent else c.surface),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) { Text(cat, color = if (on) c.onAccent else c.muted, fontSize = 11.sp) }
            }
        }
        when {
            s.loading -> Text("加载中…", color = c.muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
            s.items.isEmpty() -> {
                Text("暂无结果", color = c.muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
                Button(onClick = { vm.refresh() }, colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) { Text("重新加载") }
            }
            else -> {
                Column {
                    s.items.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { item ->
                                Column(
                                    Modifier.weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(c.surface)
                                        .border(1.dp, c.muted.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                                        .clickable { onOpenDetail(item.id) }
                                ) {
                                    AsyncImage(
                                        model = item.imageUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(96.dp)
                                    )
                                    Column(Modifier.padding(8.dp)) {
                                        Text(item.title, color = c.ink, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(item.artist, color = c.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(item.category, color = c.accent, fontSize = 10.sp)
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Text("${s.items.size} 件 · Cleveland Museum of Art 开放数据", color = c.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}
