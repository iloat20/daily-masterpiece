package com.dailymasterpiece.app.ui.common
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
@Composable
fun CachedArtworkImage( url: String, contentDescription: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop, alignment: Alignment = Alignment.Center,
    width: Int = ExhibitionImageCache.FALLBACK_WIDTH, cache: ExhibitionImageCache
) {
    val revision by cache.revision.collectAsStateWithLifecycle()
    val live = remember(url, revision, width) { cache.candidates(url, width) }
    var pinned by remember(url) { mutableStateOf<List<Any>?>(null) }
    val candidates = pinned ?: live
    if (candidates.isEmpty()) {
        Box(modifier)
        return
    }
    val localReady = candidates.firstOrNull() is java.io.File
    var attempt by remember(url, localReady) { mutableIntStateOf(0) }
    val cover = if (localReady) null else remember(url) { cache.cover(url) }
    var coverPainted by remember(url, localReady, attempt) { mutableStateOf(false) }
    var retries by remember(url) { mutableIntStateOf(0) }
    val context = LocalPlatformContext.current
    val data = candidates[attempt.coerceAtMost(candidates.lastIndex)]
    val model: Any = if (retries == 0) {
        data
    } else {
        ImageRequest.Builder(context).data(data).memoryCacheKey("$data#retry$retries")
            .build() }
    Box(modifier) {
        if (cover != null && !coverPainted) {
            AsyncImage( model = cover, contentDescription = null, contentScale = contentScale, alignment = alignment, modifier = Modifier.matchParentSize()
            ) }
        AsyncImage( model = model, contentDescription = contentDescription, contentScale = contentScale, alignment = alignment, modifier = Modifier.matchParentSize(),
            onSuccess = { pinned = candidates; coverPainted = true },
            onError = {
                if (attempt < candidates.lastIndex) {
                    attempt = attempt + 1
                } else if (retries < 1) {
                    retries = retries + 1 } }
        ) } }
