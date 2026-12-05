package com.dailymasterpiece.app.data.repo
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Yale's LUX search endpoint sits behind a CloudFront WAF that answers every
 * request with an empty 202 challenge, so live browsing cannot rely on it.
 * This curated index pins 24 public-domain YCBA paintings whose IIIF
 * manifests and images are stable; LUX remains the primary path and this
 * index is the offline / blocked-network fallback.
 */
class YaleIndex internal constructor(loader: () -> List<ExploreItem>) :
    StaticPaintingIndex("YaleIndex", loader) {
    companion object {
        private const val ASSET = "yale_24.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun empty(): YaleIndex = YaleIndex { emptyList() }
        fun fromJson(text: String): YaleIndex = YaleIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): YaleIndex = YaleIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        @Serializable
        private data class Work(
            val id: String = "", val title: String = "", val artist: String = "",
            val image: String = "", val print: String = "", val category: String = "油画"
        ) {
            fun toItem(): ExploreItem = ExploreItem(
                id = "${ExploreRepository.SOURCE_YALE}-$id", title = title, artist = artist,
                imageUrl = image, printUrl = print.ifBlank { image }, category = category
            ) } } }
