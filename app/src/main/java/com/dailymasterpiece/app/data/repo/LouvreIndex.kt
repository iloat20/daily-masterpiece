package com.dailymasterpiece.app.data.repo
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Louvre (Paris) bundled index: museum copyright, non-commercial study only. */
class LouvreIndex internal constructor(loader: () -> List<ExploreItem>) :
    StaticPaintingIndex("LouvreIndex", loader) {
    companion object {
        private const val ASSET = "louvre_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun empty(): LouvreIndex = LouvreIndex { emptyList() }
        fun fromJson(text: String): LouvreIndex = LouvreIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): LouvreIndex = LouvreIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        @Serializable
        private data class Work(
            val id: String = "", val title: String = "", val artist: String = "", val imageUrl: String = ""
        ) {
            fun toItem(): ExploreItem = ExploreItem(
                id = "${ExploreRepository.SOURCE_LOUVRE}-$id", title = title, artist = artist,
                imageUrl = imageUrl, printUrl = imageUrl, category = "油画"
            )
        }
    }
}
