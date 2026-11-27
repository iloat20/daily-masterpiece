package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.net.MiaObject

// ---------------------------------------------------------------------------
// Minneapolis Institute of Art (Mia) — anonymous Elasticsearch wrapper, CC0.
// ---------------------------------------------------------------------------
/**
 * The search response carries no image link: the URL is assembled from
 * `Cache_Location` (`010000\400\30\10436`) and `Primary_RenditionNumber`
 * (`mia_4000303.jpg`) into `img.artsmia.org/web_objects_cache/{cache}/{stem}_{size}.jpg`.
 * Two sizes exist: `_400.jpg` (grid) and `_full.jpg` (largest available).
 */
internal fun miaImage(obj: MiaObject, size: String): String {
    val cache = obj.cacheLocation.replace('\\', '/')
    val stem = obj.primaryRendition.removeSuffix(".jpg")
    if (cache.isBlank() || stem.isBlank()) return ""
    return "https://img.artsmia.org/web_objects_cache/$cache/${stem}_$size.jpg"
}

/** The endpoint mixes licensed works into every query; CC0-with-image only. */
internal val MiaObject.isUsable: Boolean
    get() = publicAccess == 1 && image == "valid" &&
        rightsType == "Public Domain" && title.isNotBlank()

internal fun MiaObject.toItem(): ExploreItem? {
    val thumb = miaImage(this, "400")
    val full = miaImage(this, "full")
    if (thumb.isBlank() || full.isBlank()) return null
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_MIA}-$id",
        title = title,
        artist = artist.trim(),
        imageUrl = thumb,
        printUrl = full,
        category = classify(classification, department)
    )
}

/**
 * The query is a path segment, so it must survive URL encoding: keep letters,
 * digits and spaces, then encode spaces manually (%20).
 */
internal fun miaQuery(raw: String): String =
    raw.filter { it.isLetterOrDigit() || it.isWhitespace() }.trim()
        .replace(Regex("\\s+"), "%20")
