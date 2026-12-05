package com.dailymasterpiece.app.ui.explore
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.Hairline
import com.dailymasterpiece.app.ui.common.LocalGalleryWidth
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.common.gridColumns
import com.dailymasterpiece.app.ui.common.pagePadding
import com.dailymasterpiece.app.ui.common.wallMaxWidth
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun CollectionScreen( id: String, sharedTransitionScope: SharedTransitionScope? = null, animatedVisibilityScope: AnimatedVisibilityScope? = null, onOpenDetail: (String) -> Unit
) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val collection = remember(id) { container.collections.byId(id) }
    val cache = container.exhibitionImages
    val c = LocalThemeColors.current
    LaunchedEffect(id) {
        collection?.let {
            container.exploreRepository.remember(it.works, "collection:$id")
            cache.warm(it) } }
    Box(Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))) {
        val galleryWidth = LocalGalleryWidth.current
        val columns = galleryWidth.gridColumns
        Column( Modifier.align(Alignment.TopCenter).widthIn(max = galleryWidth.wallMaxWidth).fillMaxSize().padding(horizontal = galleryWidth.pagePadding, vertical = 24.dp)
        ) {
            if (collection == null) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    EmptyState("该专题不存在") }
            } else {
                LazyVerticalGrid( columns = GridCells.Fixed(columns), modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (galleryWidth.isWide) 20.dp else 14.dp),
                    verticalArrangement = Arrangement.spacedBy(if (galleryWidth.isWide) 28.dp else 22.dp)
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                        Column(Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(20.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ExhibitionSeal(collection.month)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text( exhibitionCredit(collection), color = c.muted, style = GalleryType.footnote, maxLines = 1 )
                                    Spacer(Modifier.height(5.dp))
                                    Text( collection.title, color = c.ink, style = GalleryType.display, letterSpacing = 2.sp, maxLines = 2
                                    ) } }
                            if (collection.tagline.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                Text( collection.tagline, color = c.sealInk, fontSize = 12.sp, fontFamily = GoogleSans, fontStyle = FontStyle.Italic, letterSpacing = 1.5.sp
                                ) }
                            Spacer(Modifier.height(14.dp))
                            Text(collection.note, color = c.ink.copy(alpha = 0.82f), style = GalleryType.body)
                            Spacer(Modifier.height(14.dp))
                            Hairline()
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "按创作年代排列 · ${exhibitionYears(collection)} · ${collection.works.size} 件", color = c.muted, style = GalleryType.label )
                            Spacer(Modifier.height(22.dp))
                            Box( Modifier.fillMaxWidth().height(156.dp).clip(RoundedCornerShape(2.dp)).background(exhibitionWallBrush(c.frame, c.wall)).padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                ExhibitionWall(collection, cache, Modifier.fillMaxSize(), slots = 4) }
                            Spacer(Modifier.height(26.dp)) } }
                    itemsIndexed(collection.works, key = { _, item -> item.id }) { index, item ->
                        ArtworkTile( item = item, cache = cache, animate = index < 8, sharedTransitionScope = sharedTransitionScope, animatedVisibilityScope = animatedVisibilityScope
                        ) { onOpenDetail(item.id) } } } } } } }
