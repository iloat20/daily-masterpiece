package com.dailymasterpiece.app.data.repo
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Museo di Capodimonte (Naples) bundled index: Web Gallery of Art reproductions, personal study only. */
class CapodimonteIndex internal constructor(loader: () -> List<ExploreItem>) :
    StaticPaintingIndex("CapodimonteIndex", loader) {
    companion object {
        private const val ASSET = "capodimonte_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun empty(): CapodimonteIndex = CapodimonteIndex { emptyList() }
        fun fromJson(text: String): CapodimonteIndex = CapodimonteIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): CapodimonteIndex = CapodimonteIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        @Serializable
        private data class Work(
            val id: String = "", val title: String = "", val artist: String = "", val imageUrl: String = ""
        ) {
            fun toItem(): ExploreItem = ExploreItem(
                id = "${ExploreRepository.SOURCE_CAPODIMONTE}-$id", title = title, artist = artist,
                imageUrl = imageUrl, printUrl = imageUrl, category = "油画"
            )
        }
    }
}
