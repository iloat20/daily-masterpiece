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

/**
 * An artwork that prefers the pre-warmed local file.
 *
 * [ExhibitionImageCache] downloads the exhibitions before the reader opens
 * them; this composable puts that file first and keeps the network fallback
 * chain behind it. Once a frame has successfully painted, its candidate list
 * is pinned so a later cache arrival cannot blank an already-visible painting.
 *
 * Underneath sits the 256px cover bundled in the APK (if this url is one of
 * the twelve show covers). It paints on the first frame of a cold install and
 * stays as the offline floor; a real rendition — cached file or network —
 * covers it as soon as it decodes. A cached file makes the cover redundant,
 * so it is skipped in that case.
 */
@Composable
fun CachedArtworkImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    // No cached file yet -> ask the network for a slightly larger rendition
    // than the 640px one we keep on disk (see ExhibitionImageCache).
    width: Int = ExhibitionImageCache.FALLBACK_WIDTH,
    cache: ExhibitionImageCache
) {
    val revision by cache.revision.collectAsStateWithLifecycle()
    // Revision is debounced by the cache, so this is one cheap list rebuild
    // per batch of downloads, not one per file.
    val live = remember(url, revision, width) { cache.candidates(url, width) }
    var pinned by remember(url) { mutableStateOf<List<Any>?>(null) }
    val candidates = pinned ?: live
    // A file arriving mid-visit removes blank frames: key the attempt on
    // whether a local file leads the chain so a previously failed network
    // image retries at candidate 0 instead of staying stuck on the last URL.
    val localReady = candidates.firstOrNull() is java.io.File
    var attempt by remember(url, localReady) { mutableStateOf(0) }
    val cover = if (localReady) null else remember(url) { cache.cover(url) }
    // The cover is an offline floor, not a permanent second layer. Keeping it
    // under the real rendition would pin a 256px bitmap for every visible
    // tile even after the 640px file has painted; 40 cards is ~10 MB of
    // redundant pixels. Drop it on the first successful real paint for the
    // current candidate/attempt; a cache eviction or a failed candidate brings
    // the floor back instead of leaving a hole.
    var coverPainted by remember(url, localReady, attempt) { mutableStateOf(false) }

    // Some hosts have no fallback candidate: the Met's image endpoint serves a
    // single fixed url and answers 500 on a cold request often enough to be
    // noticed. One extra try under a distinct memory-cache key gives it a
    // second chance — the url itself cannot carry a cache buster, it rejects
    // query strings outright.
    var retries by remember(url) { mutableIntStateOf(0) }
    val context = LocalPlatformContext.current
    val data = candidates[attempt.coerceAtMost(candidates.lastIndex)]
    val model: Any = if (retries == 0) {
        data
    } else {
        // A fresh model instance is what makes Coil re-issue the request; the
        // key keeps the retry from reading a cached failure.
        ImageRequest.Builder(context)
            .data(data)
            .memoryCacheKey("$data#retry$retries")
            .build()
    }

    Box(modifier) {
        if (cover != null && !coverPainted) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = contentScale,
                alignment = alignment,
                modifier = Modifier.matchParentSize()
            )
        }
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = contentScale,
            alignment = alignment,
            modifier = Modifier.matchParentSize(),
            onSuccess = { pinned = candidates; coverPainted = true },
            onError = {
                if (attempt < candidates.lastIndex) {
                    attempt = attempt + 1
                } else if (retries < 1) {
                    retries = retries + 1
                }
            }
        )
    }
}
