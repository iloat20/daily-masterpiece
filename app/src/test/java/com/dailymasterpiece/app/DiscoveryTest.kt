package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.domain.Discovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The detail page turns labels into links; these are the rules that decide
 * whether a link exists and what it searches for.
 */
class DiscoveryTest {

    @Test
    fun anonymousWorksGetNoArtistLink() {
        assertNull(Discovery.artistQuery("佚名", "Unknown"))
        assertNull(Discovery.artistQuery("Unknown", "Unknown"))
        assertNull(Discovery.artistQuery("  ", "  "))
    }

    @Test
    fun artistLinkUsesTheSpellingTheMuseumsIndex() {
        // The APIs never match the Chinese transliteration; the English name is
        // what actually returns that artist's other works.
        assertEquals("Vincent van Gogh", Discovery.artistQuery("文森特·梵高", "Vincent van Gogh"))
    }

    @Test
    fun artistLinkFallsBackToTheDisplayName() {
        assertEquals("齐白石", Discovery.artistQuery("齐白石", ""))
    }

    @Test
    fun museumsMapToTheirWing() {
        assertEquals(ExploreRepository.SOURCE_CLEVELAND, Discovery.wingOf("克利夫兰艺术博物馆"))
        assertEquals(ExploreRepository.SOURCE_VA, Discovery.wingOf("维多利亚与阿尔伯特博物馆"))
        assertEquals(ExploreRepository.SOURCE_RIJKS, Discovery.wingOf("荷兰国立博物馆"))
        assertEquals(ExploreRepository.SOURCE_GETTY, Discovery.wingOf("盖蒂博物馆"))
        assertEquals(ExploreRepository.SOURCE_MET, Discovery.wingOf("大都会艺术博物馆"))
        assertEquals(ExploreRepository.SOURCE_NATIONALMUSEUM, Discovery.wingOf("瑞典国立博物馆"))
    }

    @Test
    fun withdrawnHallsDoNotLinkToAnEmptyRoom() {
        // SMK's IIIF hosts hang and Yale's Lux API answers with a WAF challenge;
        // both wings are gone, so their labels stay a terminus.
        assertNull(Discovery.wingOf("丹麦国立美术馆"))
        assertNull(Discovery.wingOf("耶鲁大学美术馆 / 英国艺术中心"))
        assertNull(Discovery.wingOf(""))
    }
}
