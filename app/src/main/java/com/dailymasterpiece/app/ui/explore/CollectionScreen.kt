package com.dailymasterpiece.app.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

/**
 * A curated collection: the note explains the thread, the grid walks through it
 * in date order. Works are cached on open so tapping one lands on the normal
 * detail screen.
 */
@Composable
fun CollectionScreen(id: String, onBack: () -> Unit, onOpenDetail: (String) -> Unit) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val collection = remember(id) { container.collections.byId(id) }
    val c = LocalThemeColors.current

    LaunchedEffect(id) {
        collection?.let { container.exploreRepository.remember(it.works, "collection:$id") }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))) {
        val columns = when {
            maxWidth < 600.dp -> 2
            maxWidth < 900.dp -> 3
            else -> 4
        }
        Column(
            Modifier.align(Alignment.TopCenter)
                .widthIn(max = 1120.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = onBack,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) { Text("‹ 返回", color = c.accent, fontSize = 12.sp) }
                Spacer(Modifier.width(12.dp))
                Text("策展专题", color = c.muted, fontSize = 12.sp, letterSpacing = 2.sp)
            }

            if (collection == null) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    EmptyState("该专题不存在")
                }
            } else {
                Spacer(Modifier.height(18.dp))
                Text(
                    collection.title, color = c.ink, fontSize = 26.sp,
                    fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, letterSpacing = 2.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(collection.note, color = c.muted, fontSize = 12.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(12.dp))
                Text(
                    "按创作年代排列 · ${collection.works.size} 件",
                    color = c.accent, fontSize = 10.sp, letterSpacing = 1.sp
                )
                Spacer(Modifier.height(16.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(collection.works, key = { _, item -> item.id }) { index, item ->
                        ArtworkTile(item, animate = index < 8) { onOpenDetail(item.id) }
                    }
                }
            }
        }
    }
}
