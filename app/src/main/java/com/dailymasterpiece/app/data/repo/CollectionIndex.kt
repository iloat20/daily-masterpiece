package com.dailymasterpiece.app.data.repo

import android.content.Context
import com.dailymasterpiece.app.data.img.CommonsImage
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** A curated selection: a title, a short note, and works ordered by date. */
data class ArtCollection(
    val id: String,
    val title: String,
    val note: String,
    val works: List<ExploreItem>
)

/**
 * Thematic collections shipped with the app (see `scripts/build_collections.mjs`).
 *
 * They are built offline from the two datasets the app already carries — the
 * 365-day seed and the NGA index — so a collection can mix museums without
 * fanning out to seven APIs, and works the reader has never opened still have a
 * reachable image.
 */
class CollectionIndex internal constructor(private val collections: List<ArtCollection>) {

    val all: List<ArtCollection> get() = collections

    fun byId(id: String): ArtCollection? = collections.firstOrNull { it.id == id }

    companion object {
        private const val ASSET = "collections.json"
        private val json = Json { ignoreUnknownKeys = true }

        fun empty(): CollectionIndex = CollectionIndex(emptyList())

        fun fromJson(text: String): CollectionIndex {
            val wire = json.decodeFromString(ListSerializer(Wire.serializer()), text)
            return CollectionIndex(
                wire.map { collection ->
                    ArtCollection(
                        id = collection.id,
                        title = collection.title,
                        note = collection.note,
                        works = collection.works.map { it.toItem() }
                    )
                }
            )
        }

        fun fromAssets(context: Context): CollectionIndex = runCatching {
            fromJson(context.assets.open(ASSET).bufferedReader().use { it.readText() })
        }.getOrDefault(empty())

        /**
         * The download URL follows the same rule as every other source, so a
         * Cleveland work still resolves to `_print.jpg` and an NGA work to
         * `!2400,2400` without the asset having to store both.
         */
        private fun Work.toItem(): ExploreItem = ExploreItem(
            id = id,
            title = title,
            artist = artist,
            imageUrl = image,
            printUrl = CommonsImage.highResUrl(image),
            category = category
        )
    }

    @Serializable
    private data class Wire(
        val id: String,
        val title: String,
        val note: String,
        val works: List<Work>
    )

    @Serializable
    private data class Work(
        val id: String,
        val title: String,
        val artist: String,
        val image: String,
        val category: String
    )
}
