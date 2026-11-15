package com.dailymasterpiece.app.ui.nav

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Navigation 3 replaces string routes with typed keys on the backstack.
 *
 * [rememberNavBackStack] persists through a nav3 serializer that looks each
 * key up by class name and hands it to kotlinx-serialization's reflective
 * `serializer()` — without [Serializable] on every key the first composition
 * throws and the app crashes on launch.
 */
@Serializable
sealed interface AppDestination : NavKey, java.io.Serializable

/** The four bottom-bar tabs. */
@Serializable
data object TodayKey : AppDestination

@Serializable
data object TimelineKey : AppDestination

@Serializable
data object SettingsKey : AppDestination

/**
 * The explorer. [source]/[query]/[category] carry what a detail-page label
 * jumped here with; the tab root is [ExploreKey] with all fields blank.
 */
@Serializable
data class ExploreKey(
    val source: String = "",
    val query: String = "",
    val category: String = ""
) : AppDestination

/** Today's painting, opened from the daily card or the timeline. */
@Serializable
data class ArtworkDetailKey(val id: Int) : AppDestination

/** An explore-hall work, opened from the wall or a collection. */
@Serializable
data class ExploreDetailKey(val sourceId: String) : AppDestination

/** A curated collection, opened from the strip above the wall. */
@Serializable
data class CollectionKey(val id: String) : AppDestination

/** Code licence, museum credits and the privacy note, opened from Settings. */
@Serializable
data object LegalKey : AppDestination
