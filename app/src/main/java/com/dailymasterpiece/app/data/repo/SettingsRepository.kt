package com.dailymasterpiece.app.data.repo
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
enum class AppTheme { NOCTURNE, ARCHIVE, MINERAL }
enum class Quality { ORIGINAL, LARGE, SMALL }
private val Context.ds by preferencesDataStore("settings")
class SettingsRepository(private val context: Context) {
    private val THEME = stringPreferencesKey("theme")
    private val PUSH = booleanPreferencesKey("push")
    private val TIME = stringPreferencesKey("push_time")
    private val QUALITY = stringPreferencesKey("quality")
    val themeFlow: Flow<AppTheme> = context.ds.data.map { runCatching { AppTheme.valueOf(it[THEME] ?: "NOCTURNE") }.getOrDefault(AppTheme.NOCTURNE) }
    val pushEnabledFlow: Flow<Boolean> = context.ds.data.map { it[PUSH] ?: true }
    val pushTimeFlow: Flow<String> = context.ds.data.map { it[TIME] ?: "08:00" }
    val qualityFlow: Flow<Quality> = context.ds.data.map { runCatching { Quality.valueOf(it[QUALITY] ?: "ORIGINAL") }.getOrDefault(Quality.ORIGINAL) }
    suspend fun setTheme(t: AppTheme) { context.ds.edit { it[THEME] = t.name } }
    suspend fun setPushEnabled(v: Boolean) { context.ds.edit { it[PUSH] = v } }
    suspend fun setPushTime(v: String) { context.ds.edit { it[TIME] = v } }
    suspend fun setQuality(v: Quality) { context.ds.edit { it[QUALITY] = v.name } }
}