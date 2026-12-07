package com.dailymasterpiece.app.data.repo
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Pushkin State Museum of Fine Arts bundled index: museum copyright, non-commercial study only. */
class PushkinIndex internal constructor(loader: () -> List<ExploreItem>) :
    StaticPaintingIndex("PushkinIndex", loader) {
    companion object {
        private const val ASSET = "pushkin_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun empty(): PushkinIndex = PushkinIndex { emptyList() }
        fun fromJson(text: String): PushkinIndex = PushkinIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): PushkinIndex = PushkinIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        @Serializable
        private data class Work(
            val id: String = "", val title: String = "", val artist: String = "", val imageUrl: String = ""
        ) {
            fun toItem(): ExploreItem = ExploreItem(
                id = "${ExploreRepository.SOURCE_PUSHKIN}-$id", title = title, artist = artist,
                imageUrl = imageUrl, printUrl = imageUrl, category = "油画"
            )
        }
    }
}
