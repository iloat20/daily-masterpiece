package com.dailymasterpiece.app.data.repo
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** National Gallery (London) bundled index: CC BY-NC-ND 4.0, non-commercial, attribution required. */
class NationalGalleryIndex internal constructor(loader: () -> List<ExploreItem>) :
    StaticPaintingIndex("NationalGalleryIndex", loader) {
    companion object {
        private const val ASSET = "nationalgallery_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun empty(): NationalGalleryIndex = NationalGalleryIndex { emptyList() }
        fun fromJson(text: String): NationalGalleryIndex = NationalGalleryIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): NationalGalleryIndex = NationalGalleryIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        @Serializable
        private data class Work(
            val id: String = "", val title: String = "", val artist: String = "", val imageUrl: String = ""
        ) {
            fun toItem(): ExploreItem = ExploreItem(
                id = "${ExploreRepository.SOURCE_NGL}-$id", title = title, artist = artist,
                imageUrl = imageUrl, printUrl = imageUrl, category = "油画"
            )
        }
    }
}
