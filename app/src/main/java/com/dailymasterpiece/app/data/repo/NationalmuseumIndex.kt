package com.dailymasterpiece.app.data.repo

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.random.Random

/**
 * Nationalmuseum Stockholm publishes its paintings through a IIIF image
 * server, but not through a query API the app can call anonymously. The
 * museum's own collection site is a Next.js front end with pre-rendered
 * object pages; its media portal exposes pixels, not catalogue rows.
 *
 * The app therefore ships the public-domain oil paintings from the two
 * painting collections ("Old master paintings", "19th century paintings"),
 * built by `scripts/build_nationalmuseum_index.py`. Browse and keyword
 * search run in memory, exactly like [NgaIndex]. Only images whose object
 * page carries the public-domain mark are included; CC BY-SA photographs
 * are left out because the Explore card cannot show the photographer credit.
 */
class NationalmuseumIndex internal constructor(private val loader: () -> List<ExploreItem>) {

    private val items: List<ExploreItem> by lazy {
        runCatching { loader() }
            .onFailure { Log.e(TAG, "Nationalmuseum index could not be loaded", it) }
            .getOrDefault(emptyList())
    }
    private val searchKeys: List<String> by lazy {
        items.map { "${it.title} ${it.artist}".lowercase() }
    }

    suspend fun browse(limit: Int, seed: Long = System.nanoTime()): List<ExploreItem> =
        withContext(Dispatchers.Default) {
            if (items.isEmpty() || limit <= 0) return@withContext emptyList()
            if (items.size <= limit) return@withContext items.shuffled(Random(seed))
            val start = Random(seed).nextInt(items.size - limit)
            items.subList(start, start + limit)
        }

    suspend fun search(query: String, limit: Int): List<ExploreItem> =
        withContext(Dispatchers.Default) {
            val q = query.trim().lowercase()
            if (q.isEmpty() || limit <= 0) return@withContext emptyList()
            items.indices
                .filter { searchKeys[it].contains(q) }
                .sortedBy { if (items[it].title.lowercase().contains(q)) 0 else 1 }
                .take(limit)
                .map { items[it] }
        }

    companion object {
        private const val TAG = "NationalmuseumIndex"
        private const val ASSET = "nationalmuseum_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }

        fun empty(): NationalmuseumIndex = NationalmuseumIndex { emptyList() }

        fun fromJson(text: String): NationalmuseumIndex = NationalmuseumIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() }
        }

        fun fromAssets(context: Context): NationalmuseumIndex = NationalmuseumIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() }
        }

        private fun imageUrl(uuid: String, size: String): String =
            "https://nationalmuseumse.iiifhosting.com/iiif/$uuid/full/$size/0/default.jpg"

        private fun Work.toItem(): ExploreItem = ExploreItem(
            id = "${ExploreRepository.SOURCE_NATIONALMUSEUM}-$id",
            title = title,
            artist = artist,
            imageUrl = imageUrl(uuid, "!800,800"),
            // The IIIF server caps this collection at 1000 px; asking for more
            // returns 501. `full/full` is the largest rendition it will serve.
            printUrl = imageUrl(uuid, "full"),
            category = "油画"
        )
    }

    @Serializable
    private data class Work(
        val id: String = "",
        val title: String = "",
        val artist: String = "",
        val uuid: String = ""
    )
}
