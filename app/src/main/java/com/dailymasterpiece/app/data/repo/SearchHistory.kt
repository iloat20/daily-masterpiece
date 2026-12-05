package com.dailymasterpiece.app.data.repo

import kotlinx.coroutines.flow.Flow

/** Small, platform-free search history model; SettingsRepository persists it. */
object RecentSearches {
    const val MAX = 8
    private const val SEPARATOR = '\u001F'
    private const val MAX_QUERY_LENGTH = 48
    private val WHITESPACE = Regex("\\s+")

    fun normalize(raw: String): String? {
        val value = raw.trim()
            .replace(SEPARATOR, ' ')
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace(WHITESPACE, " ")
            .take(MAX_QUERY_LENGTH)
            .trim()
        return value.ifBlank { null }
    }

    fun add(existing: List<String>, query: String): List<String> {
        val value = normalize(query) ?: return existing.take(MAX)
        return (listOf(value) + existing.filterNot { it.equals(value, ignoreCase = true) })
            .take(MAX)
    }

    fun encode(values: List<String>): String = values
        .mapNotNull(::normalize)
        .distinctBy { it.lowercase() }
        .take(MAX)
        .joinToString(SEPARATOR.toString())

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrEmpty()) return emptyList()
        return raw.split(SEPARATOR)
            .mapNotNull(::normalize)
            .distinctBy { it.lowercase() }
            .take(MAX)
    }
}

/** Lets ExploreViewModel depend on search history without owning DataStore. */
interface SearchHistory {
    val recentSearchesFlow: Flow<List<String>>
    suspend fun recordSearch(query: String)
    suspend fun clearRecentSearches()
}
