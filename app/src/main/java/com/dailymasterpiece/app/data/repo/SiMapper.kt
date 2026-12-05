package com.dailymasterpiece.app.data.repo
import com.dailymasterpiece.app.data.net.SiRow
import com.dailymasterpiece.app.data.net.SiText
internal const val SI_PAINTING_QUERY = "(unit_code:SAAM OR unit_code:NPG OR unit_code:HMSG) AND " +
        "online_media_type:Images AND object_type:Paintings"
internal val SI_RESERVED_RE = Regex("""[+\-&|!(){}\[\]^"~*?:\\/]""")
internal val SI_WHITESPACE_RE = Regex("\\s+")
internal fun siQuery(raw: String): String {
    val cleaned = SI_RESERVED_RE.replace(raw, " ").replace(SI_WHITESPACE_RE, " ").trim()
    if (cleaned.isBlank()) return SI_PAINTING_QUERY
    return "$cleaned AND $SI_PAINTING_QUERY" }
internal fun siArtist(names: List<SiText>): String {
    val artist = names.firstOrNull { it.label.equals("Artist", true) }?.content?.trim().orEmpty()
    if (artist.isBlank() || artist.startsWith("Unidentified", true)) return ""
    return artist.substringBefore(", born").trim() }
internal fun siCategory(medium: String): String = when {
    medium.contains("oil", true) -> "油画"
    medium.contains("print", true) -> "版画"
    else -> "其他" }
internal fun siSized(url: String, max: Int): String {
    if (!url.contains("ids.si.edu/ids/deliveryService")) return url
    val clean = url.substringBefore("&max=").substringBefore("?max=")
    val separator = if (clean.contains('?')) "&" else "?"
    return "$clean${separator}max=$max" }
internal fun SiRow.toItem(): ExploreItem? {
    val dnr = content.descriptiveNonRepeating ?: return null
    val media = dnr.onlineMedia?.media?.firstOrNull { it.content.isNotBlank() } ?: return null
    val medium = content.freetext?.physicalDescription
        ?.firstOrNull { it.label.equals("Medium", true) }?.content.orEmpty()
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_SI}-${dnr.recordId.ifBlank { id }}",
        title = title.replace(HTML_TAG_RE, "").trim().ifBlank { "Untitled" }, artist = siArtist(content.freetext?.name.orEmpty()),
        imageUrl = siSized(media.content, 800), printUrl = siSized(media.content, 2400), category = siCategory(medium)
    ) }
