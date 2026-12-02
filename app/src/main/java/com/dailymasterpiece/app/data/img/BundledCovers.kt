package com.dailymasterpiece.app.data.img

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The handful of 256px covers shipped inside the APK.
 *
 * The twelve exhibition cards normally paint from [ExhibitionImageCache]:
 * a 640px file downloaded on Wi-Fi when the app starts. On a cold install —
 * or for a reader who never joins Wi-Fi — that file does not exist yet and the
 * strip used to sit empty. These covers are the floor under it: a few hundred
 * kilobytes for the whole year, painted instantly, replaced by the real
 * rendition as soon as one arrives.
 *
 * Only the twelve shows' cover spreads are included, and only from museums
 * that grant an open licence (see `scripts/build_cover_thumbnails.mjs`).
 */
class BundledCovers private constructor(private val byUrl: Map<String, String>) {

    /** `file:///android_asset/covers/….webp`, or null when this url is not bundled. */
    fun of(url: String): String? = byUrl[url]

    companion object {
        /** Used by tests and by any code path without a Context. */
        val EMPTY = BundledCovers(emptyMap())

        private const val INDEX = "covers/index.json"
        // Parsing runs once on app start; a configured singleton keeps the
        // Json machinery from being rebuilt on every call.
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Reads the generated index once. A malformed or missing index simply
         * disables the placeholders — the strip then behaves as before.
         */
        fun fromAssets(context: Context): BundledCovers = runCatching {
            val text = context.assets.open(INDEX).bufferedReader().use { it.readText() }
            val index = json.decodeFromString<CoverIndex>(text)
            BundledCovers(index.covers.associate { it.url to "file:///android_asset/${it.asset}" })
        }.getOrDefault(EMPTY)
    }
}

@Serializable
private data class CoverIndex(
    val version: Int = 1,
    val width: Int = 0,
    val covers: List<Cover> = emptyList()
)

@Serializable
private data class Cover(
    val url: String,
    val asset: String,
    val bytes: Long = 0
)
