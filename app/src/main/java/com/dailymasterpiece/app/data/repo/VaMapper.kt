package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.net.VaRecord

// ---------------------------------------------------------------------------
// V&A (api.vam.ac.uk) — the only source that returns its IIIF image id inline.
// ---------------------------------------------------------------------------
internal fun classifyVa(type: String, place: String): String {
    if (place.contains("China", true)) return "中国画"
    if (place.contains("Japan", true)) return "日本画"
    val t = type.lowercase()
    return when {
        t.contains("painting") -> "油画"
        t.contains("print") || t.contains("drawing") || t.contains("etching") ||
            t.contains("engraving") || t.contains("watercolo") || t.contains("poster") ||
            t.contains("illustration") || t.contains("lithograph") || t.contains("woodcut") -> "版画"
        else -> "其他"
    }
}

internal fun VaRecord.toItem(): ExploreItem? {
    if (imageId.isBlank()) return null
    val base = "https://framemark.vam.ac.uk/collections/$imageId/full"
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_VA}-$systemNumber",
        title = title.ifBlank { "Untitled" },
        artist = maker?.name.orEmpty(),
        imageUrl = "$base/!800,800/0/default.jpg",
        printUrl = "$base/!2400,2400/0/default.jpg",
        category = classifyVa(objectType, place)
    )
}
