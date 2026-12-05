package com.dailymasterpiece.app.data.repo
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
class NationalmuseumIndex internal constructor(loader: () -> List<ExploreItem>) :
    StaticPaintingIndex("NationalmuseumIndex", loader) {
    companion object {
        private const val ASSET = "nationalmuseum_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun empty(): NationalmuseumIndex = NationalmuseumIndex { emptyList() }
        fun fromJson(text: String): NationalmuseumIndex = NationalmuseumIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): NationalmuseumIndex = NationalmuseumIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        private fun imageUrl(uuid: String, size: String): String = "https://nationalmuseumse.iiifhosting.com/iiif/$uuid/full/$size/0/default.jpg"
        private fun Work.toItem(): ExploreItem = ExploreItem(
            id = "${ExploreRepository.SOURCE_NATIONALMUSEUM}-$id", title = title, artist = artist, imageUrl = imageUrl(uuid, "!800,800"), printUrl = imageUrl(uuid, "full"), category = "油画"
        ) }
    @Serializable
    private data class Work( val id: String = "", val title: String = "", val artist: String = "", val uuid: String = ""
    ) }
