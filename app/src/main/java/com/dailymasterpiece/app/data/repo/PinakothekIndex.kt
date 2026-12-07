package com.dailymasterpiece.app.data.repo
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Bavarian State Painting Collections bundled index: CC BY-SA 3.0 / CC0 images, attribution required. */
class PinakothekIndex internal constructor(loader: () -> List<ExploreItem>) :
    StaticPaintingIndex("PinakothekIndex", loader) {
    companion object {
        private const val ASSET = "pinakothek_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun empty(): PinakothekIndex = PinakothekIndex { emptyList() }
        fun fromJson(text: String): PinakothekIndex = PinakothekIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): PinakothekIndex = PinakothekIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        @Serializable
        private data class Work(
            val id: String = "", val title: String = "", val artist: String = "", val imageUrl: String = ""
        ) {
            fun toItem(): ExploreItem = ExploreItem(
                id = "${ExploreRepository.SOURCE_PINAKOTHEK}-$id", title = title, artist = artist,
                imageUrl = imageUrl, printUrl = imageUrl, category = "油画"
            )
        }
    }
}
