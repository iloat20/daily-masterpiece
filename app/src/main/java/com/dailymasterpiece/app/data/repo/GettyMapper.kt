package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.net.GettyRecord
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

// ---------------------------------------------------------------------------
// Getty — search hits carry no image URL; the IIIF id lives in the manifest.
// ---------------------------------------------------------------------------
internal val GETTY_IMAGE_RE = Regex("""media\.getty\.edu/iiif/image/([0-9a-fA-F-]{8,})""")

/** Also used by the Yale manifest walker, hence `internal` rather than `private`. */
internal fun gettyStrings(el: JsonElement?): List<String> =
    (el as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()

internal fun gettyMeta(root: JsonElement, needle: String): String {
    val md = (root as? JsonObject)?.get("metadata") as? JsonArray ?: return ""
    for (entry in md) {
        val o = entry as? JsonObject ?: continue
        val label = gettyStrings((o["label"] as? JsonObject)?.get("en")).joinToString(" ")
        if (label.contains(needle, true)) {
            return gettyStrings((o["value"] as? JsonObject)?.get("en")).joinToString(" ")
        }
    }
    return ""
}

internal fun classifyGetty(objectType: String, material: String): String {
    val s = "$objectType $material".lowercase()
    return when {
        s.contains("painting") || s.contains("oil") || s.contains("canvas") ||
            s.contains("tempera") || s.contains("watercolo") -> "油画"
        s.contains("print") || s.contains("drawing") || s.contains("etching") -> "版画"
        else -> "其他"
    }
}

internal fun GettyRecord.toItem(imageId: String, category: String): ExploreItem {
    val artist = producers.firstOrNull { p -> p.role.any { it.equals("Artist", true) } }?.primary_name
        ?: producers.firstOrNull()?.primary_name.orEmpty()
    val base = "https://media.getty.edu/iiif/image/$imageId/full"
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_GETTY}-${object_number.ifBlank { accession_number }}",
        title = primary_name.ifBlank { "Untitled" },
        artist = artist,
        imageUrl = "$base/!800,800/0/default.jpg",
        printUrl = "$base/!2400,2400/0/default.jpg",
        category = category
    )
}
