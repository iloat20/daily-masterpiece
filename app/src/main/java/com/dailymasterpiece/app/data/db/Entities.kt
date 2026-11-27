package com.dailymasterpiece.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "paintings")
data class Painting(
    @PrimaryKey val id: Int,
    val title: String,
    val titleEn: String,
    val artist: String,
    val artistEn: String,
    val year: String,
    val medium: String,
    val size: String,
    val museum: String,
    val department: String,
    val accession: String,
    val category: String,
    val description: String,
    val commonsUrl: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val imageBytes: Long
)

@Serializable
@Entity(tableName = "poems")
data class Poem(
    @PrimaryKey val id: Int,
    val line: String,
    val dynasty: String,
    val author: String,
    val title: String,
    val appreciation: String,
    val pairIndex: Int
)

@Entity(tableName = "history")
data class DailyHistory(
    @PrimaryKey val epochDay: Long,
    val paintingId: Int,
    val viewedAt: Long
)

/**
 * A painting the reader kept. Keyed by painting, not by day: the same work can
 * come back in a later year, and saving it twice should not create two rows.
 */
@Entity(tableName = "favorites")
data class Favorite(
    @PrimaryKey val paintingId: Int,
    val savedAt: Long
)

@Entity(tableName = "explore_cache")
data class ExploreCache(
    @PrimaryKey val sourceId: String,
    val source: String,
    val title: String,
    val artist: String,
    val imageUrl: String,
    val printUrl: String,
    val category: String,
    val fetchedAt: Long
)
