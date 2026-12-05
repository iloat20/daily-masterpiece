package com.dailymasterpiece.app.data.repo
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
enum class Quality { ORIGINAL, LARGE, SMALL }
private val Context.ds by preferencesDataStore("settings")
class SettingsRepository(private val context: Context) : SearchHistory {
    private val PUSH = booleanPreferencesKey("push")
    private val TIME = stringPreferencesKey("push_time")
    private val QUALITY = stringPreferencesKey("quality")
    private val RECENT = stringPreferencesKey("recent_searches")
    val pushEnabledFlow: Flow<Boolean> = context.ds.data.map { it[PUSH] ?: true }
    val pushTimeFlow: Flow<String> = context.ds.data.map { it[TIME] ?: "08:00" }
    val qualityFlow: Flow<Quality> = context.ds.data.map { runCatching { Quality.valueOf(it[QUALITY] ?: "ORIGINAL") }.getOrDefault(Quality.ORIGINAL) }
    override val recentSearchesFlow: Flow<List<String>> = context.ds.data.map { RecentSearches.decode(it[RECENT]) }
    suspend fun setPushEnabled(v: Boolean) { context.ds.edit { it[PUSH] = v } }
    suspend fun setPushTime(v: String) { context.ds.edit { it[TIME] = v } }
    suspend fun setQuality(v: Quality) { context.ds.edit { it[QUALITY] = v.name } }
    override suspend fun recordSearch(query: String) {
        context.ds.edit { prefs ->
            prefs[RECENT] = RecentSearches.encode(RecentSearches.add(RecentSearches.decode(prefs[RECENT]), query)) } }
    override suspend fun clearRecentSearches() { context.ds.edit { it.remove(RECENT) } } }
