package com.dailymasterpiece.app.data.repo
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
class NgaIndex internal constructor(loader: () -> List<ExploreItem>) :
    StaticPaintingIndex("NgaIndex", loader) {
    companion object {
        private const val ASSET = "nga_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun empty(): NgaIndex = NgaIndex { emptyList() }
        fun fromJson(text: String): NgaIndex = NgaIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): NgaIndex = NgaIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        private fun imageUrl(uuid: String, size: String): String = "https://api.nga.gov/iiif/$uuid/full/$size/0/default.jpg"
        private fun Work.toItem(): ExploreItem = ExploreItem(
            id = "${ExploreRepository.SOURCE_NGA}-$id", title = title, artist = artist, imageUrl = imageUrl(uuid, "!800,800"), printUrl = imageUrl(uuid, "!2400,2400"), category = "油画"
        ) }
    @Serializable
    private data class Work( val id: String = "", val title: String = "", val artist: String = "", val date: String = "", val uuid: String = ""
    ) }
