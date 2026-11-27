package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.net.SiRow
import com.dailymasterpiece.app.data.net.SiText

// ---------------------------------------------------------------------------
// Smithsonian Open Access (EDAN) — 19 museums behind one endpoint, CC0 images.
// ---------------------------------------------------------------------------

/**
 * The endpoint silently ignores `fq` — `q=monet&fq=unit_code:SAAM` still came
 * back with Smithsonian Libraries records — so every restriction has to live
 * inside `q`. Only the three art museums are asked for: the other units index
 * archives, oral histories and natural-history specimens under the same query
 * language, and `object_type` alone still returns 10k "paintings" from them.
 */
internal const val SI_PAINTING_QUERY =
    "(unit_code:SAAM OR unit_code:NPG OR unit_code:HMSG) AND " +
        "online_media_type:Images AND object_type:Paintings"

/** Lucene reserves these; a typed `(monet)` must not become a syntax error. */
internal val SI_RESERVED_RE = Regex("""[+\-&|!(){}\[\]^"~*?:\\/]""")
internal val SI_WHITESPACE_RE = Regex("\\s+")

internal fun siQuery(raw: String): String {
    val cleaned = SI_RESERVED_RE.replace(raw, " ").replace(SI_WHITESPACE_RE, " ").trim()
    if (cleaned.isBlank()) return SI_PAINTING_QUERY
    return "$cleaned AND $SI_PAINTING_QUERY"
}

/** `freetext.name` reads "Alphonse Jongers, born Mezieres, France 1872-died …". */
internal fun siArtist(names: List<SiText>): String {
    val artist = names.firstOrNull { it.label.equals("Artist", true) }?.content?.trim().orEmpty()
    if (artist.isBlank() || artist.startsWith("Unidentified", true)) return ""
    return artist.substringBefore(", born").trim()
}

internal fun siCategory(medium: String): String = when {
    medium.contains("oil", true) -> "油画"
    medium.contains("print", true) -> "版画"
    else -> "其他"
}

internal fun SiRow.toItem(): ExploreItem? {
    val dnr = content.descriptiveNonRepeating ?: return null
    val media = dnr.onlineMedia?.media?.firstOrNull { it.content.isNotBlank() } ?: return null
    val medium = content.freetext?.physicalDescription
        ?.firstOrNull { it.label.equals("Medium", true) }?.content.orEmpty()
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_SI}-${dnr.recordId.ifBlank { id }}",
        title = title.replace(HTML_TAG_RE, "").trim().ifBlank { "Untitled" },
        artist = siArtist(content.freetext?.name.orEmpty()),
        imageUrl = media.content,
        printUrl = media.content,
        category = siCategory(medium)
    )
}
