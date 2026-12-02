package com.dailymasterpiece.app.ui.explore

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

/**
 * A curated collection: a hanging wall introduces the show, the label gives
 * the curatorial thread, and the grid walks through every work in date order.
 * All images are pre-warmed by ExhibitionImageCache, so the wall and the first
 * row are already on screen when the reader walks in.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun CollectionScreen(
    id: String,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onOpenDetail: (String) -> Unit
) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val collection = remember(id) { container.collections.byId(id) }
    val cache = container.exhibitionImages
    val c = LocalThemeColors.current

    LaunchedEffect(id) {
        collection?.let {
            container.exploreRepository.remember(it.works, "collection:$id")
            // Covers first: if the reader opened a month the app had not
            // warmed yet, its wall fills in before the grid scrolls into view.
            cache.warm(it)
        }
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
            if (collection == null) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    EmptyState("该专题不存在")
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                        Column(Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(18.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ExhibitionSeal(collection.month)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        exhibitionCredit(collection), color = c.muted,
                                        fontSize = 8.sp, letterSpacing = 1.sp, maxLines = 1
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        collection.title, color = c.ink, fontSize = 26.sp,
                                        fontFamily = GoogleSans, fontWeight = FontWeight.Bold,
                                        letterSpacing = 2.sp, lineHeight = 34.sp, maxLines = 2
                                    )
                                }
                            }
                            if (collection.tagline.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    collection.tagline, color = c.seal, fontSize = 12.sp,
                                    fontFamily = GoogleSans, letterSpacing = 1.5.sp
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(collection.note, color = c.muted, fontSize = 12.sp, lineHeight = 19.sp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "按创作年代排列 · ${exhibitionYears(collection)} · ${collection.works.size} 件",
                                color = c.accent, fontSize = 10.sp, letterSpacing = 1.sp
                            )
                            Spacer(Modifier.height(16.dp))
                            // The hang: four works, already cached, before the grid.
                            Box(
                                Modifier.fillMaxWidth().height(150.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(exhibitionWallBrush(c.frame, c.wall))
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                ExhibitionWall(collection, cache, Modifier.fillMaxSize(), slots = 4)
                            }
                            Spacer(Modifier.height(18.dp))
                        }
                    }
                    itemsIndexed(collection.works, key = { _, item -> item.id }) { index, item ->
                        ArtworkTile(
                            item = item,
                            cache = cache,
                            animate = index < 8,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope
                        ) { onOpenDetail(item.id) }
                    }
                }
            }
        }
    }
}
