package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.net.DpmRow

// ---------------------------------------------------------------------------
// 故宫博物院 数字文物库 — Chinese paintings, no maker field in the list API.
// ---------------------------------------------------------------------------

/** Also used by the Smithsonian mapper to strip its `<span>` highlights. */
internal val HTML_TAG_RE = Regex("<[^>]*>")

/**
 * `name` carries the search highlight (`<span style="color:#e5ba87">…`), so the
 * clean `suggestName` is preferred; older records only fill `name`.
 */
internal fun DpmRow.toItem(): ExploreItem? {
    if (hasImage != "1" || centerImage.isBlank()) return null
    val cleanTitle = suggestName.ifBlank { name.replace(HTML_TAG_RE, "") }.trim()
    if (cleanTitle.isBlank()) return null
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_DPM}-$uuid",
        title = cleanTitle,
        // The collection API exposes no maker; the title usually names the
        // painter ("郎世宁狮子玉轴"), so an empty artist beats a wrong "佚名".
        artist = "",
        imageUrl = "$centerImage?imageMogr2/thumbnail/800x/format/jpg",
        printUrl = centerImage,
        category = "中国画"
    )
}
