package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.net.SmkItem

// ---------------------------------------------------------------------------
// SMK (Denmark) — anonymous API with real keyword search.
// ---------------------------------------------------------------------------
internal fun classifySmk(names: List<String>): String {
    val s = names.joinToString(" ").lowercase()
    return when {
        s.contains("maleri") || s.contains("akvarel") -> "油画"
        s.contains("grafik") || s.contains("radering") || s.contains("tegning") ||
            s.contains("træsnit") || s.contains("litografi") || s.contains("stik") -> "版画"
        else -> "其他"
    }
}

internal fun SmkItem.toItem(): ExploreItem? {
    if (imageIiifId.isBlank()) return null
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_SMK}-$objectNumber",
        title = titles.firstOrNull()?.title.orEmpty().ifBlank { "Untitled" },
        artist = artist.firstOrNull().orEmpty(),
        imageUrl = "$imageIiifId/full/!800,800/0/default.jpg",
        printUrl = "$imageIiifId/full/!2400,2400/0/default.jpg",
        category = classifySmk(objectNames.map { it.name })
    )
}
