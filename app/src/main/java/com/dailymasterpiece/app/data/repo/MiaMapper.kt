package com.dailymasterpiece.app.data.repo
import com.dailymasterpiece.app.data.net.MiaObject
internal fun miaImage(obj: MiaObject, size: String): String {
    val cache = obj.cacheLocation.replace('\\', '/')
    val stem = obj.primaryRendition.removeSuffix(".jpg")
    if (cache.isBlank() || stem.isBlank()) return ""
    return "https://img.artsmia.org/web_objects_cache/$cache/${stem}_$size.jpg" }
internal val MiaObject.isUsable: Boolean
    get() = publicAccess == 1 && image == "valid" &&
        rightsType == "Public Domain" && title.isNotBlank()
internal fun MiaObject.toItem(): ExploreItem? {
    val thumb = miaImage(this, "400")
    val full = miaImage(this, "full")
    if (thumb.isBlank() || full.isBlank()) return null
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_MIA}-$id", title = title, artist = artist.trim(), imageUrl = thumb, printUrl = full, category = classify(classification, department)
    ) }
internal fun miaQuery(raw: String): String =
    raw.filter { it.isLetterOrDigit() || it.isWhitespace() }.trim().replace(Regex("\\s+"), "%20")
