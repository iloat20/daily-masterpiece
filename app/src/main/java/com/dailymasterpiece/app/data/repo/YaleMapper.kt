package com.dailymasterpiece.app.data.repo
import com.dailymasterpiece.app.data.net.LuxObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
internal val YALE_IIIF_RE = Regex("""https://images\.collections\.yale\.edu/iiif/2/[a-z0-9:.-]+""")
internal val YALE_THUMB_RE = Regex("""/thumbnail/(ycba|yuag|ypm|ylc)/obj/([0-9]+)""")
internal val YALE_UNITS = setOf("ycba", "yuag")
internal val YALE_OPEN_RIGHTS = listOf("No Copyright", "CC0", "Public Domain")
internal fun classifyLux(labels: List<String>): String {
    val s = labels.joinToString(" ").lowercase()
    return when {
        s.contains("painting") -> "油画"
        s.contains("drawing") || s.contains("print") -> "版画"
        else -> "其他" } }
internal fun LuxObject.toItem(iiifBase: String): ExploreItem? {
    if (_label.isBlank()) return null
    val artist = produced_by.part.firstOrNull()?.carried_out_by
        ?.firstOrNull { it._label.isNotBlank() }?._label.orEmpty()
    val year = produced_by.timespan.begin_of_the_begin.take(4)
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_YALE}-${id.substringAfterLast('/')}", title = _label, artist = artist, imageUrl = "$iiifBase/full/!800,800/0/default.jpg", printUrl = "$iiifBase/full/!2400,2400/0/default.jpg",
        category = classifyLux(classified_as.map { it._label })
    ) }
internal fun findImageUseRights(el: JsonElement): String? {
    when (el) {
        is JsonObject -> {
            val label = gettyStrings((el["label"] as? JsonObject)?.get("en")).joinToString(" ")
            if (label.contains("Image Use Rights", true)) {
                val value = gettyStrings((el["value"] as? JsonObject)?.get("en")).joinToString(" ")
                if (value.isNotBlank()) return value }
            for (value in el.values) findImageUseRights(value)?.let { return it } }
        is JsonArray -> for (value in el) findImageUseRights(value)?.let { return it } else -> Unit }
    return null }
