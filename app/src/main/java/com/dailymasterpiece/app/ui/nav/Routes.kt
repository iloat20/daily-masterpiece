package com.dailymasterpiece.app.ui.nav
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
@Serializable
sealed interface AppDestination : NavKey, java.io.Serializable
@Serializable
data object TodayKey : AppDestination
@Serializable
data object TimelineKey : AppDestination
@Serializable
data object SettingsKey : AppDestination
@Serializable
data class ExploreKey( val source: String = "", val query: String = "", val category: String = "" ) : AppDestination
@Serializable
data class ArtworkDetailKey(val id: Int) : AppDestination
@Serializable
data class ExploreDetailKey(val sourceId: String) : AppDestination
@Serializable
data class CollectionKey(val id: String) : AppDestination
@Serializable
data object LegalKey : AppDestination
