package com.dailymasterpiece.app.data.repo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// ---------------------------------------------------------------------------
// Rijksmuseum (data.rijksmuseum.nl) — Linked Art, browse-only. Everything below
// is "read a deeply nested JSON blob into one flat ExploreItem".
// ---------------------------------------------------------------------------

internal fun JsonObject.arr(name: String): List<JsonElement> =
    (this[name] as? JsonArray)?.toList() ?: emptyList()

internal fun JsonObject.str(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

/** Linked Art values are sometimes a string, a list, or {content|_label}. */
internal fun rijksText(el: JsonElement?): String = when (el) {
    null -> ""
    is JsonPrimitive -> el.contentOrNull ?: ""
    is JsonArray -> el.firstNotNullOfOrNull { rijksText(it).takeIf(String::isNotBlank) } ?: ""
    is JsonObject -> el.str("content") ?: el.str("_label") ?: ""
    // JsonElement's only remaining subclass is JsonNull, which the exhaustive
    // `when` already routes to the empty string (Kotlin 2.4 flags a redundant else).
}

internal fun rijksImage(root: JsonObject): String =
    root.arr("subject_of")
        .flatMap { (it as? JsonObject)?.arr("digitally_carried_by") ?: emptyList() }
        .flatMap { (it as? JsonObject)?.arr("access_point") ?: emptyList() }
        .mapNotNull { (it as? JsonObject)?.str("id") }
        .firstOrNull { it.contains("iiif.micr.io") }
        ?: ""

// `access_point.id` is either the bare IIIF service ("…/mPymb") or a full
// image URL ("…/mPymb/full/max/0/default.jpg"); both must yield a sized URL.
private val IIIF_SIZE_RE = Regex("""/full/[^/]+/""")

internal fun rijksSized(id: String, size: String): String =
    if (id.contains("/full/")) {
        id.replace(IIIF_SIZE_RE, "/full/$size/")
    } else {
        "$id/full/$size/0/default.jpg"
    }

internal fun rijksTitle(root: JsonObject): String =
    root.arr("identified_by")
        .mapNotNull { it as? JsonObject }
        .firstOrNull { it.str("type") == "Name" }
        ?.let { rijksText(it["content"]) }
        ?.takeIf { it.isNotBlank() }
        ?: ""

internal fun rijksArtist(root: JsonObject): String {
    val parts = (root["produced_by"] as? JsonObject)?.arr("part") ?: emptyList()
    val persons = parts.mapNotNull { it as? JsonObject }.flatMap { p ->
        p.arr("carried_out_by") +
            p.arr("assigned_by").flatMap { (it as? JsonObject)?.arr("assigned") ?: emptyList() }
    }.mapNotNull { it as? JsonObject }.filter { it.str("type") == "Person" }

    for (p in persons) {
        when (val n = p["notation"]) {
            is JsonArray -> {
                val en = n.mapNotNull { it as? JsonObject }
                    .firstOrNull { it.str("@language") == "en" }?.str("@value")
                if (!en.isNullOrBlank()) return en
                val any = n.mapNotNull { (it as? JsonObject)?.str("@value") }.firstOrNull { it.isNotBlank() }
                if (!any.isNullOrBlank()) return any
            }
            is JsonPrimitive -> {
                val s = n.contentOrNull?.trim()
                if (!s.isNullOrBlank()) return s
            }
            else -> Unit
        }
    }
    return ""
}

internal fun rijksYear(root: JsonObject): String {
    val produced = root["produced_by"] as? JsonObject ?: return ""
    val ts = ((produced.arr("part").firstOrNull() as? JsonObject)?.get("timespan") as? JsonObject)
        ?: (produced["timespan"] as? JsonObject) ?: return ""
    val raw = ts.str("begin_of_the_begin") ?: ts.str("end_of_the_end") ?: return ""
    return raw.take(4)
}

internal fun rijksAccession(root: JsonObject): String =
    root.arr("identified_by").mapNotNull { it as? JsonObject }
        .firstOrNull { it["classified_as"]?.toString()?.contains("object number") == true }
        ?.let { rijksText(it["content"]) }
        ?: ""
