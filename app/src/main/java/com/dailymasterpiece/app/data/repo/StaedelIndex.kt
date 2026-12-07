package com.dailymasterpiece.app.data.repo
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Städel Museum (Frankfurt am Main) bundled index: metadata CC0 1.0, images public domain. */
class StaedelIndex internal constructor(loader: () -> List<ExploreItem>) :
    StaticPaintingIndex("StaedelIndex", loader) {
    companion object {
        private const val ASSET = "staedel_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun empty(): StaedelIndex = StaedelIndex { emptyList() }
        fun fromJson(text: String): StaedelIndex = StaedelIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): StaedelIndex = StaedelIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        @Serializable
        private data class Work(
            val id: String = "", val title: String = "", val artist: String = "", val imageUrl: String = ""
        ) {
            fun toItem(): ExploreItem = ExploreItem(
                id = "${ExploreRepository.SOURCE_STAEDEL}-$id", title = title, artist = artist,
                imageUrl = imageUrl, printUrl = imageUrl, category = "油画"
            )
        }
    }
}
