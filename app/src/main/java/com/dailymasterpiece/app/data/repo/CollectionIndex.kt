package com.dailymasterpiece.app.data.repo

import android.content.Context
import android.util.Log
import com.dailymasterpiece.app.data.img.CommonsImage
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** A curated selection: a title, a short note, and works ordered by date. */
data class ArtCollection(
    val id: String,
    val title: String,
    val note: String,
    /** Calendar month 1..12 this exhibition hangs in (yearly cycle). */
    val month: Int = 0,
    /** A short curatorial line that gives each hang its own character. */
    val tagline: String = "",
    /** Cross-collection credit shown on the wall label, e.g. "14 位名家 · 3 家开放馆藏". */
    val credit: String = "",
    /** Earliest and latest creation year, for the wall label. */
    val yearFrom: Int = 0,
    val yearTo: Int = 0,
    val works: List<ExploreItem>
)

/**
 * Monthly *thematic* exhibitions shipped with the app (see
 * `scripts/build_thematic_collections.mjs`). Each month hangs one clearly
 * named art-historical subject — Renaissance, Baroque, Impressionism… — with
 * exactly thirty signed masterworks borrowed across the open-access collections.
 * The list order IS the calendar: `month = 1` opens in January, `month = 12` in
 * December, then the cycle restarts — the same yearly anchor as the daily
 * selector (2026-01-01).
 *
 * They are built offline from the datasets the app already carries (the 365-day
 * seed and the NGA open-data index), so every image URL is reachable from the
 * same CDNs the rest of the app uses.
 */
class CollectionIndex internal constructor(private val collections: List<ArtCollection>) {

    val all: List<ArtCollection> get() = collections

    fun byId(id: String): ArtCollection? = collections.firstOrNull { it.id == id }

    /** The exhibition that hangs in calendar month 1..12 (yearly cycle). */
    fun forCalendarMonth(calendarMonth: Int): ArtCollection? =
        collections.firstOrNull { it.month == ((calendarMonth - 1) % 12 + 1) }

    companion object {
        private const val ASSET = "collections.json"
        private val json = Json { ignoreUnknownKeys = true }

        fun empty(): CollectionIndex = CollectionIndex(emptyList())

        fun fromJson(text: String): CollectionIndex {
            val wire = json.decodeFromString(ListSerializer(Wire.serializer()), text)
            return CollectionIndex(
                wire.mapIndexed { index, collection ->
                    ArtCollection(
                        id = collection.id,
                        title = collection.title,
                        note = collection.note,
                        month = if (collection.month > 0) collection.month else index + 1,
                        tagline = collection.tagline,
                        credit = collection.credit,
                        yearFrom = collection.works.minOfOrNull { it.year } ?: 0,
                        yearTo = collection.works.maxOfOrNull { it.year } ?: 0,
                        works = collection.works.map { it.toItem() }
                    )
                }
            )
        }

        fun fromAssets(context: Context): CollectionIndex = runCatching {
            fromJson(context.assets.open(ASSET).bufferedReader().use { it.readText() })
        }.onFailure { Log.e("CollectionIndex", "asset load failed", it) }
            .getOrDefault(empty())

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
        val month: Int = 0,
        val tagline: String = "",
        val credit: String = "",
        val works: List<Work>
    )

    @Serializable
    private data class Work(
        val id: String,
        val title: String,
        val artist: String,
        val image: String,
        val category: String,
        val year: Int = 0
    )
}
