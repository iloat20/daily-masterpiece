package com.dailymasterpiece.app.domain

import com.dailymasterpiece.app.data.repo.ExploreRepository

/**
 * Turns a wall label into the next stop in Explore.
 *
 * The detail page used to be a dead end: the artist and museum were plain text.
 * Everything that decides "where can this label go" lives here, so the rules are
 * testable without a screen — and so the UI cannot invent a destination that
 * holds nothing.
 */
object Discovery {

    private val ANONYMOUS =
        Regex("^(佚名|匿名|无名|unknown|anonymous|anon\\.?|unidentified).*", RegexOption.IGNORE_CASE)

    fun isAnonymous(artist: String): Boolean = ANONYMOUS.matches(artist.trim())

    /**
     * Artist name the museum endpoints can actually match.
     *
     * The Chinese name is a local transliteration the APIs never index —
     * searching 文森特·梵高 returns zero results, while `Vincent van Gogh`
     * returns his other works. Null when the work has no author to follow.
     */
    fun artistQuery(artist: String, artistEn: String): String? {
        if (isAnonymous(artist) || isAnonymous(artistEn)) return null
        return artistEn.trim().ifBlank { artist.trim() }.ifBlank { null }
    }

    /**
     * Wing that holds [museum]. Only wings that can actually open belong here:
     * SMK and Yale were withdrawn after their image endpoints stopped serving
     * (SMK's IIIF hosts hang, Yale's Lux API answers with a WAF challenge), so
     * their works stay a terminus instead of sending the reader to an empty
     * room. The Met and Nationalmuseum are back because both have reachable
     * image services.
     */
    fun wingOf(museum: String): String? = when {
        museum.contains("克利夫兰") -> ExploreRepository.SOURCE_CLEVELAND
        museum.contains("维多利亚") -> ExploreRepository.SOURCE_VA
        museum.contains("荷兰国立") -> ExploreRepository.SOURCE_RIJKS
        museum.contains("盖蒂") -> ExploreRepository.SOURCE_GETTY
        museum.contains("大都会") -> ExploreRepository.SOURCE_MET
        museum.contains("故宫") -> ExploreRepository.SOURCE_DPM
        museum.contains("国家美术馆") -> ExploreRepository.SOURCE_NGA
        museum.contains("瑞典国立") -> ExploreRepository.SOURCE_NATIONALMUSEUM
        museum.contains("明尼阿波利斯") -> ExploreRepository.SOURCE_MIA
        museum.contains("特列季亚科夫") -> ExploreRepository.SOURCE_TRETYAKOV
        else -> null
    }
}
