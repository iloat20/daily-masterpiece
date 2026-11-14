package com.dailymasterpiece.app.data.repo

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.random.Random

/**
 * The National Gallery of Art publishes its collection as a 130k-row CSV dump
 * under CC0 — there is no query API and no per-object endpoint, so nothing can
 * be fetched at runtime.
 *
 * The app therefore ships a filtered index (public-domain paintings with a
 * primary open-access image, see `scripts/build_nga_index.py`) and answers both
 * browse and keyword search from memory. That also makes this wing the only one
 * that keeps working with the network down.
 *
 * Parsing 415 KB of JSON is deferred to the first query and runs on
 * [Dispatchers.Default]: building it eagerly would block the first frame of the
 * Explore tab.
 */
class NgaIndex internal constructor(private val loader: () -> List<ExploreItem>) {

    // The loader is deferred to the first query on Dispatchers.Default. It must
    // also own the failure boundary: a malformed asset used to throw here,
    // outside every try/catch on the browse path, and crash the app.
    private val items: List<ExploreItem> by lazy {
        runCatching { loader() }
            .onFailure { Log.e(TAG, "NGA index could not be loaded", it) }
            .getOrDefault(emptyList())
    }
    private val searchKeys: List<String> by lazy {
        items.map { "${it.title} ${it.artist}".lowercase() }
    }

    /**
     * A random window into the collection: 2,916 works cannot be shown at once,
     * and always returning the same 24 would make the wing look small.
     */
    suspend fun browse(limit: Int, seed: Long = System.nanoTime()): List<ExploreItem> =
        withContext(Dispatchers.Default) {
            if (items.isEmpty() || limit <= 0) return@withContext emptyList()
            if (items.size <= limit) return@withContext items.shuffled(Random(seed))
            val start = Random(seed).nextInt(items.size - limit)
            items.subList(start, start + limit)
        }

    /** Title matches rank above artist-only matches; order is otherwise stable. */
    suspend fun search(query: String, limit: Int): List<ExploreItem> =
        withContext(Dispatchers.Default) {
            val q = query.trim().lowercase()
            if (q.isEmpty() || limit <= 0) return@withContext emptyList()
            items.indices
                .filter { searchKeys[it].contains(q) }
                .sortedBy { if (items[it].title.lowercase().contains(q)) 0 else 1 }
                .take(limit)
                .map { items[it] }
        }

    companion object {
        private const val TAG = "NgaIndex"
        private const val ASSET = "nga_paintings.json"
        private val json = Json { ignoreUnknownKeys = true }

        fun empty(): NgaIndex = NgaIndex { emptyList() }

        fun fromJson(text: String): NgaIndex = NgaIndex {
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() }
        }

        // Both the 424 KB disk read and the JSON decode happen inside the
        // deferred loader (i.e. on Dispatchers.Default), not in the first
        // composition of the Explore tab.
        fun fromAssets(context: Context): NgaIndex = NgaIndex {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString(ListSerializer(Work.serializer()), text).map { it.toItem() }
        }

        private fun imageUrl(uuid: String, size: String): String =
            "https://api.nga.gov/iiif/$uuid/full/$size/0/default.jpg"

        private fun Work.toItem(): ExploreItem = ExploreItem(
            id = "${ExploreRepository.SOURCE_NGA}-$id",
            title = title,
            artist = artist,
            imageUrl = imageUrl(uuid, "!800,800"),
            printUrl = imageUrl(uuid, "!2400,2400"),
            category = "油画"
        )
    }

    /** Mirrors one row of `app/src/main/assets/nga_paintings.json`. */
    @Serializable
    private data class Work(
        val id: String = "",
        val title: String = "",
        val artist: String = "",
        val date: String = "",
        val uuid: String = ""
    )

}
