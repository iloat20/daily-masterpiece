package com.dailymasterpiece.app.data.repo
import android.content.Context
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
class FamousIndex internal constructor(private val loader: () -> List<ExploreItem>) {
    private val items: List<ExploreItem> by lazy {
        runCatching { loader() }
            .onFailure { Log.e(TAG, "famous index could not be loaded", it) }
            .getOrDefault(emptyList()) }
    private val bySource: Map<String, List<ExploreItem>> by lazy {
        items.groupBy { sourceOf(it.id) } }
    fun items(source: String, limit: Int = 24): List<ExploreItem> = bySource[source].orEmpty().take(limit.coerceAtLeast(0))
    fun all(): List<ExploreItem> = items
    fun count(source: String): Int = bySource[source].orEmpty().size
    companion object {
        private const val TAG = "FamousIndex"
        private const val ASSET = "famous_24.json"
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        fun empty(): FamousIndex = FamousIndex { emptyList() }
        fun fromJson(text: String): FamousIndex = FamousIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        fun fromAssets(context: Context): FamousIndex = FamousIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() } }
        internal fun sourceOf(id: String): String = when {
            id.startsWith("dpm-") -> ExploreRepository.SOURCE_DPM
            id.startsWith("mia-") -> ExploreRepository.SOURCE_MIA
            id.startsWith("famous-") -> id.removePrefix("famous-").substringBefore("-")
            else -> "" }
        private fun Work.toItem(): ExploreItem = ExploreItem( id = id, title = title, artist = artist, imageUrl = image,
            printUrl = print.ifBlank { image },
            category = category.ifBlank { "油画" }
        ) }
    @Serializable
    private data class Work( val id: String = "", val title: String = "", val artist: String = "", val image: String = "", val print: String = "", val category: String = "油画"
    ) }
