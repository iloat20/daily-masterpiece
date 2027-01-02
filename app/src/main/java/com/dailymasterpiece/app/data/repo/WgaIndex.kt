package com.dailymasterpiece.app.data.repo

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Search-only museums bundled from the Web Gallery of Art catalogue
 * (Hermitage, Prado, Uffizi, Berlin, Orsay, KHM, Thyssen, Accademia, Pitti,
 * Dresden, Brera, MFA Boston, Borghese, Art Institute of Chicago, Mauritshuis,
 * Van Gogh Museum). WGA reproductions are personal study only, so these halls
 * are search-only: no door, no browse entry, metadata plus hot-linked WGA
 * artwork and image URLs, always labelled "Web Gallery of Art 图像 · 仅个人研习".
 */
class WgaIndex internal constructor(private val loader: () -> Map<String, List<ExploreItem>>) {
    private val bySource: Map<String, StaticPaintingIndex> by lazy {
        val out = LinkedHashMap<String, StaticPaintingIndex>()
        for ((source, items) in loader()) out[source] = StaticPaintingIndex("WgaIndex:$source") { items }
        out }
    fun owns(source: String): Boolean = source in SOURCES
    suspend fun browse(source: String, limit: Int): List<ExploreItem> =
        bySource[source]?.browse(limit) ?: emptyList()
    suspend fun search(source: String, query: String, limit: Int): List<ExploreItem> =
        bySource[source]?.search(query, limit) ?: emptyList()
    companion object {
        private const val ASSET = "wga_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }
        val SOURCES: List<String> = ExploreRepository.SEARCH_ONLY_SOURCES
        fun empty(): WgaIndex = WgaIndex { emptyMap() }
        fun fromJson(text: String): WgaIndex = WgaIndex { parse(text) }
        fun fromAssets(context: Context): WgaIndex = WgaIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            parse(text) }
        private fun parse(text: String): Map<String, List<ExploreItem>> {
            val raw = json.decodeFromString(
                MapSerializer(String.serializer(), ListSerializer(Work.serializer())), text
            )
            return raw.mapValues { (source, works) ->
                works.map { work ->
                    ExploreItem(
                        id = "$source-${work.id}", title = work.title, artist = work.artist,
                        imageUrl = work.imageUrl, printUrl = work.imageUrl, category = "油画"
                    ) } } }
        @Serializable
        private data class Work(
            val id: String = "", val title: String = "", val artist: String = "", val imageUrl: String = ""
        ) } }
