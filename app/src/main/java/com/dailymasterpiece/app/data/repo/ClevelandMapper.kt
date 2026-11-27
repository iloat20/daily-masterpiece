package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.net.ClevelandArtwork

// Classify by the artwork's `type` (what the query filters on). Department is
// only a fallback for responses without `type`; "Chinese" is the sole signal
// for 中国画 — Japanese/Asian works used to be mislabelled as Chinese paintings.
// Cleveland sends singular forms ("Painting"), Mia plural ones ("Paintings").
internal fun classify(type: String, department: String): String = when {
    department.contains("Chinese", true) -> "中国画"
    type.equals("Painting", true) || type.equals("Paintings", true) -> "油画"
    type.equals("Print", true) || type.equals("Prints", true) ||
        type.equals("Drawing", true) || type.equals("Drawings", true) -> "版画"
    department.contains("Painting", true) -> "油画"
    department.contains("Print", true) || department.contains("Drawing", true) ||
        department.contains("Photograph", true) || department.contains("Textile", true) -> "版画"
    else -> "其他"
}

internal fun hasWebImage(a: ClevelandArtwork): Boolean = !a.images?.web?.url.isNullOrBlank()

internal fun ClevelandArtwork.toItem(): ExploreItem {
    val web = images?.web?.url.orEmpty()
    val print = images?.print?.url?.takeIf { it.isNotBlank() } ?: web
    val artist = creators.firstOrNull { it.description.isNotBlank() }?.description ?: ""
    return ExploreItem(
        id = id.toString(),
        title = title.ifBlank { "Untitled" },
        artist = artist,
        imageUrl = web,
        printUrl = print,
        category = classify(type, department)
    )
}
