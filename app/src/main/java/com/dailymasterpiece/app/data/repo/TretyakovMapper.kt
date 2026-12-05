package com.dailymasterpiece.app.data.repo
import com.dailymasterpiece.app.data.net.TretyakovItem
internal fun classifyTretyakov(styles: List<String>): String {
    val s = styles.joinToString(" ").lowercase()
    return when {
        s.contains("graphic") || s.contains("print") || s.contains("drawing") -> "版画"
        s.isBlank() -> "其他"
        else -> "油画" } }
internal fun TretyakovItem.toItem(): ExploreItem? {
    if (name.isBlank() || author.isEmpty()) return null
    val thumb = pictureThumb.firstOrNull() ?: picture.firstOrNull() ?: return null
    val full = pictureBig.firstOrNull() ?: picture.firstOrNull() ?: thumb
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_TRETYAKOV}-$id", title = name, artist = author.first().name, imageUrl = thumb, printUrl = full,
        category = classifyTretyakov(style.map { it.propertyNameEnValue })
    ) }
