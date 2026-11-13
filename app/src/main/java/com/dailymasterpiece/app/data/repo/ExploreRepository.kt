package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.db.ExploreCache
import com.dailymasterpiece.app.data.db.ExploreDao
import com.dailymasterpiece.app.data.net.ClevelandApi
import com.dailymasterpiece.app.data.net.ClevelandArtwork
import kotlin.random.Random

data class ExploreItem(
    val id: String,
    val title: String,
    val artist: String,
    val imageUrl: String,
    val printUrl: String,
    val category: String
)

object ExploreFilter {
    fun apply(items: List<ExploreItem>, category: String, query: String): List<ExploreItem> = items.filter {
        (category == "全部" || it.category == category) &&
            (query.isBlank() || (it.title + " " + it.artist + " " + it.category).lowercase().contains(query.lowercase().trim()))
    }
}

private fun classify(department: String): String = when {
    department.contains("Chinese", true) || department.contains("Asian", true) || department.contains("Japan", true) -> "中国画"
    department.contains("Painting", true) -> "油画"
    department.contains("Print", true) || department.contains("Drawing", true) || department.contains("Photograph", true) || department.contains("Textile", true) -> "版画"
    else -> "其他"
}

private fun ClevelandArtwork.toItem(): ExploreItem {
    val web = images?.web?.url ?: ""
    val print = images?.print?.url ?: web
    val artist = creators.firstOrNull { it.description.isNotBlank() }?.description ?: ""
    return ExploreItem(
        id = id.toString(),
        title = title.ifBlank { "Untitled" },
        artist = artist,
        imageUrl = web,
        printUrl = print,
        category = classify(department)
    )
}

class ExploreRepository(
    private val api: ClevelandApi,
    private val dao: ExploreDao
) {
    // Restrict to actual paintings — a bare has_image query returns masks, combs, folios, etc.
    suspend fun refresh(department: String = PAINTINGS_DEPARTMENT): List<ExploreItem> {
        return try {
            val skip = Random.nextInt(0, 8000)
            val resp = api.list(limit = 24, skip = skip, department = department)
            val items = resp.data.filter { it.images?.web?.url != null }.map { it.toItem() }
            if (items.isEmpty()) return cached()
            val now = System.currentTimeMillis()
            dao.insertAll(items.map {
                ExploreCache(it.id, "cleveland", it.title, it.artist, it.imageUrl, it.printUrl, it.category, now)
            })
            items
        } catch (e: Exception) {
            cached()
        }
    }

    suspend fun cached(): List<ExploreItem> =
        dao.recent(24).map { ExploreItem(it.sourceId, it.title, it.artist, it.imageUrl, it.printUrl, it.category) }

    suspend fun byId(sourceId: String): ExploreItem? {
        val c = dao.byId(sourceId) ?: return null
        return ExploreItem(c.sourceId, c.title, c.artist, c.imageUrl, c.printUrl, c.category)
    }

    companion object {
        const val PAINTINGS_DEPARTMENT = "European Painting and Sculpture"
    }
}
