package com.dailymasterpiece.app.data.repo
import android.content.Context
import android.util.Log
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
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
            .getOrDefault(empty()) } }
