package com.dailymasterpiece.app.data.img
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
class BundledCovers private constructor(private val byUrl: Map<String, String>) {
    fun of(url: String): String? = byUrl[url]
    companion object {
        val EMPTY = BundledCovers(emptyMap())
        private const val INDEX = "covers/index.json"
        private val json = Json { ignoreUnknownKeys = true }
        fun fromAssets(context: Context): BundledCovers = runCatching {
            val text = context.assets.open(INDEX).bufferedReader().use { it.readText() }
            val index = json.decodeFromString<CoverIndex>(text)
            BundledCovers(index.covers.associate { it.url to "file:///android_asset/${it.asset}" })
        }.getOrDefault(EMPTY) } }
@Serializable
private data class CoverIndex( val version: Int = 1, val width: Int = 0, val covers: List<Cover> = emptyList() )
@Serializable
private data class Cover( val url: String, val asset: String, val bytes: Long = 0 )
