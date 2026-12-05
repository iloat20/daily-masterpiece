package com.dailymasterpiece.app.data.repo
import com.dailymasterpiece.app.data.net.DpmRow
internal val HTML_TAG_RE = Regex("<[^>]*>")
internal fun DpmRow.toItem(): ExploreItem? {
    if (hasImage != "1" || centerImage.isBlank()) return null
    val cleanTitle = suggestName.ifBlank { name.replace(HTML_TAG_RE, "") }.trim()
    if (cleanTitle.isBlank()) return null
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_DPM}-$uuid", title = cleanTitle, artist = "", imageUrl = "$centerImage?imageMogr2/thumbnail/800x/format/jpg", printUrl = centerImage, category = "中国画"
    ) }
