package com.dailymasterpiece.app.data.repo

import android.content.Context
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Curated first screen for every museum wing.
 *
 * The museum APIs can return thousands of works, but their default browse
 * streams are random. That made a wing's first 24 cards look like a storage
 * room rather than a collection: Thomas Moran next to an anonymous sketch.
 * This index pins 24 catalogued highlights per wing (Met and Rijks borrow a
 * few live highlights because their bundled sets are shorter).
 *
 * The loader is deferred: parsing the asset on the first Explore frame would
 * add a disk read to the cold-start path. [items] is only touched from
 * `ExploreRepository.browse`, which already runs off the main thread.
 */
class FamousIndex internal constructor(private val loader: () -> List<ExploreItem>) {

    private val items: List<ExploreItem> by lazy {
        runCatching { loader() }
            .onFailure { Log.e(TAG, "famous index could not be loaded", it) }
            .getOrDefault(emptyList())
    }

    private val bySource: Map<String, List<ExploreItem>> by lazy {
        items.groupBy { sourceOf(it.id) }
    }

    /** Curated works for [source], in asset order. Never shuffled. */
    fun items(source: String, limit: Int = 24): List<ExploreItem> =
        bySource[source].orEmpty().take(limit.coerceAtLeast(0))

    fun count(source: String): Int = bySource[source].orEmpty().size

    companion object {
        private const val TAG = "FamousIndex"
        private const val ASSET = "famous_24.json"
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        fun empty(): FamousIndex = FamousIndex { emptyList() }

        /** Used by tests and by the asset loader; Android `Context` stays out of the parser. */
        fun fromJson(text: String): FamousIndex = FamousIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() }
        }

        fun fromAssets(context: Context): FamousIndex = FamousIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() }
        }

        /**
         * Local highlights use `famous-{source}-{n}`; DPM and Mia extras keep
         * their museum ids (`dpm-{uuid}`, `mia-{objectId}`). Splitting on the
         * first dash after `famous-` also keeps `famous-va-extra-...` in V&A.
         */
        internal fun sourceOf(id: String): String = when {
            id.startsWith("dpm-") -> ExploreRepository.SOURCE_DPM
            id.startsWith("mia-") -> ExploreRepository.SOURCE_MIA
            id.startsWith("famous-") -> id.removePrefix("famous-").substringBefore("-")
            else -> ""
        }

        private fun Work.toItem(): ExploreItem = ExploreItem(
            id = id,
            title = title,
            artist = artist,
            imageUrl = image,
            printUrl = print.ifBlank { image },
            category = category.ifBlank { "油画" }
        )
    }

    /** Mirrors one row of `app/src/main/assets/famous_24.json`. */
    @Serializable
    private data class Work(
        val id: String = "",
        val title: String = "",
        val artist: String = "",
        val image: String = "",
        val print: String = "",
        val category: String = "油画"
    )
}
