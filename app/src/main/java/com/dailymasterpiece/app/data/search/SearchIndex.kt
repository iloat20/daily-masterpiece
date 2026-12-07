package com.dailymasterpiece.app.data.search

import android.util.Log
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.repo.ArtistAliases
import com.dailymasterpiece.app.data.repo.CollectionIndex
import com.dailymasterpiece.app.data.repo.ExploreItem
import com.dailymasterpiece.app.data.repo.FamousIndex
import com.dailymasterpiece.app.data.repo.PaintingSource
import com.dailymasterpiece.app.domain.Museums
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.Normalizer
import java.util.Locale

/**
 * Local read model for Explore search. It never touches the network: the
 * bundled collections, the curated 24-per-museum list and the daily seed are
 * indexed once per process, then queried in memory. Network results can be
 * layered on top later without making the first result wait for a museum API.
 */
class SearchIndex(
    private val collections: CollectionIndex? = null,
    private val famous: FamousIndex? = null,
    private val paintings: PaintingSource? = null,
    private val seedReady: Deferred<Unit>? = null
) {
    private data class Doc(
        val item: ExploreItem,
        val title: String,
        val artist: String,
        val haystack: String
    )

    private val mutex = Mutex()

    @Volatile
    private var docs: List<Doc>? = null
    @Volatile
    private var generation = 0

    suspend fun documentCount(): Int = load().size

    suspend fun byId(id: String): ExploreItem? = load().firstOrNull { it.item.id == id }?.item

    fun invalidate() {
        generation++
        docs = null
    }

    suspend fun search(query: String, limit: Int = 24): List<ExploreItem> {
        if (limit <= 0) return emptyList()
        val raw = query.trim()
        if (raw.isEmpty()) return emptyList()
        val needles = ArtistAliases.variants(raw)
            .map(::normalize)
            .filter { it.isNotEmpty() }
            .distinct()
        if (needles.isEmpty()) return emptyList()
        return load()
            .asSequence()
            .map { it to score(it, needles) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<Doc, Int>> { it.second }.thenBy { it.first.item.title })
            .map { it.first.item }
            .distinctBy { it.id }
            .take(limit)
            .toList()
    }

    private suspend fun load(): List<Doc> {
        docs?.let { return it }
        return mutex.withLock {
            docs ?: run {
                val gen = generation
                val built = build()
                if (gen == generation) docs = built
                built
            }
        }
    }

    private suspend fun build(): List<Doc> {
        val byId = LinkedHashMap<String, ExploreItem>()
        fun add(item: ExploreItem) {
            if (item.id.isBlank() || item.imageUrl.isBlank()) return
            byId.putIfAbsent(item.id, item)
        }
        collections?.all?.forEach { collection -> collection.works.forEach(::add) }
        famous?.all()?.forEach(::add)
        val dailySource = paintings
        if (dailySource != null && (seedReady == null || seedReady.isCompleted)) {
            // 普通加载失败回退为空文档（跳过每日种子这一路）；但协程取消必须向上传播，
            // 不能被这里的 Exception 吞成空索引。
            try {
                dailySource.all().forEach { painting -> add(painting.toItem()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 日志是最佳努力项：纯 JVM 单测里 android.util.Log 未被 mock，
                // 不能让打日志本身破坏「回退空文档」的降级路径。
                try { Log.w(TAG, "daily index skipped", e) } catch (_: Exception) {}
            }
        }
        return byId.values.map { item ->
            val museum = Museums.forId(item.id)
            Doc(
                item = item,
                title = normalize(item.title),
                artist = normalize(item.artist),
                haystack = normalize("${item.title} ${item.artist} ${item.category} $museum")
            )
        }
    }

    private fun score(doc: Doc, needles: List<String>): Int {
        var best = 0
        for (needle in needles) {
            best = when {
                doc.title == needle -> maxOf(best, 100)
                doc.title.startsWith(needle) -> maxOf(best, 80)
                doc.title.contains(needle) -> maxOf(best, 60)
                doc.artist.contains(needle) -> maxOf(best, 50)
                doc.haystack.contains(needle) -> maxOf(best, 20)
                else -> best
            }
        }
        return best
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .replace(NOISE, "")

    private fun Painting.toItem(): ExploreItem = ExploreItem(
        id = "daily-$id",
        title = title.ifBlank { titleEn },
        artist = artist.ifBlank { artistEn },
        imageUrl = commonsUrl,
        printUrl = CommonsImage.highResUrl(commonsUrl),
        category = category.ifBlank { "油画" }
    )

    companion object {
        private const val TAG = "SearchIndex"
        private val DIACRITICS = Regex("\\p{M}+")
        private val NOISE = Regex("[\\s\\p{Punct}·•，。：；！？、（）【】《》‘’“”—–]")
    }
}
