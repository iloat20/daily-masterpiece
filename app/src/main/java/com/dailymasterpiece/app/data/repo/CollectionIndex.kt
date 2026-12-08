package com.dailymasterpiece.app.data.repo
import android.content.Context
import android.util.Log
import com.dailymasterpiece.app.data.img.CommonsImage
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
data class ArtCollection( val id: String, val title: String, val note: String, val month: Int = 0, val tagline: String = "", val credit: String = "", val yearFrom: Int = 0, val yearTo: Int = 0,
    val works: List<ExploreItem> )
class CollectionIndex internal constructor(private val collections: List<ArtCollection>) {
    val all: List<ArtCollection> get() = collections
    fun byId(id: String): ArtCollection? = collections.firstOrNull { it.id == id }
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
                    ) }
            ) }
        fun fromAssets(context: Context): CollectionIndex = runCatching {
            fromJson(context.assets.open(ASSET).bufferedReader().use { it.readText() })
        }.onFailure { Log.e("CollectionIndex", "asset load failed", it) }.getOrDefault(empty())
        /** A downloaded year wins; otherwise the bundle that shipped with the APK. */
        fun load(context: Context, store: com.dailymasterpiece.app.data.content.ContentStore): CollectionIndex {
            val remote = store.exhibitionsText()
            if (remote != null) {
                val parsed = runCatching { fromJson(remote) }
                    .onFailure { Log.e("CollectionIndex", "download load failed", it) }
                    .getOrNull()
                if (parsed != null && parsed.all.size == 12) return parsed
            }
            return fromAssets(context)
        }
        private fun Work.toItem(): ExploreItem = ExploreItem( id = id, title = title, artist = artist, imageUrl = image, printUrl = CommonsImage.highResUrl(image), category = category
        ) }
    @Serializable
    private data class Wire( val id: String, val title: String, val note: String, val month: Int = 0, val tagline: String = "", val credit: String = "", val works: List<Work> )
    @Serializable
    private data class Work( val id: String, val title: String, val artist: String, val image: String, val category: String, val year: Int = 0
    ) }
