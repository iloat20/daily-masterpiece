package com.dailymasterpiece.app.data.repo
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Whitney Museum of American Art bundled index: museum copyright, non-commercial study only. */
class WhitneyIndex internal constructor(loader: () -> List<ExploreItem>) :
    StaticPaintingIndex("WhitneyIndex", loader) {
    companion object {
        private const val ASSET = "whitney_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun empty(): WhitneyIndex = WhitneyIndex { emptyList() }
        fun fromJson(text: String): WhitneyIndex = WhitneyIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): WhitneyIndex = WhitneyIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        @Serializable
        private data class Work(
            val id: String = "", val title: String = "", val artist: String = "", val imageUrl: String = ""
        ) {
            fun toItem(): ExploreItem = ExploreItem(
                id = "${ExploreRepository.SOURCE_WHITNEY}-$id", title = title, artist = artist,
                imageUrl = imageUrl, printUrl = imageUrl, category = "油画"
            )
        }
    }
}
