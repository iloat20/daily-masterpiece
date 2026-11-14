package com.dailymasterpiece.app.data.repo

import android.content.Context
import android.util.Log
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * M2 "Met mirror": objectID -> verified Wikimedia Commons original.
 *
 * The Met's own image host (images.metmuseum.org) is blocked on some networks,
 * so known Met highlights are paired with their Commons originals. Entries are
 * the 6 works verified in the design spec; the map is a plain asset so it can
 * grow without code changes.
 */
class MetMirror(private val urls: Map<String, String>) {
    fun resolve(objectId: Int): String? = urls[objectId.toString()]?.takeIf { it.isNotBlank() }
    fun knownIds(): List<Int> = urls.keys.mapNotNull { it.toIntOrNull() }

    companion object {
        fun empty(): MetMirror = MetMirror(emptyMap())

        fun fromAssets(context: Context): MetMirror = runCatching {
            val text = context.assets.open("met_mirror.json").bufferedReader().use { it.readText() }
            val map = Json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), text)
            MetMirror(map)
        }.onFailure { Log.e("MetMirror", "asset load failed", it) }
            .getOrDefault(empty())
    }
}
