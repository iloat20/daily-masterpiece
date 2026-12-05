package com.dailymasterpiece.app.data.repo
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.random.Random

/** Shared read-only index for museums that publish their collection as a bundled JSON file. */
open class StaticPaintingIndex internal constructor(
    private val tag: String,
    private val loader: () -> List<ExploreItem>
) {
    private val items: List<ExploreItem> by lazy {
        runCatching { loader() }
            .onFailure { Log.e(tag, "$tag index could not be loaded", it) }
            .getOrDefault(emptyList()) }
    private val searchKeys: List<String> by lazy {
        items.map { "${it.title} ${it.artist}".lowercase() } }
    suspend fun browse(limit: Int, seed: Long = System.nanoTime()): List<ExploreItem> =
        withContext(Dispatchers.Default) {
            if (items.isEmpty() || limit <= 0) return@withContext emptyList()
            if (items.size <= limit) return@withContext items.shuffled(Random(seed))
            val start = Random(seed).nextInt(items.size - limit)
            items.subList(start, start + limit) }
    suspend fun search(query: String, limit: Int): List<ExploreItem> =
        withContext(Dispatchers.Default) {
            val q = query.trim().lowercase()
            if (q.isEmpty() || limit <= 0) return@withContext emptyList()
            items.indices
                .filter { searchKeys[it].contains(q) }
                .sortedBy { if (items[it].title.lowercase().contains(q)) 0 else 1 }.take(limit)
                .map { items[it] } }
}
