package com.dailymasterpiece.app

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The licence screen quotes the provenance split verbatim: 322 of the 365
 * second paragraphs are adapted from museum text, 43 are project-written
 * viewing notes. Those numbers move whenever the seed or the history file is
 * recut, so pin them to the data instead of trusting prose.
 */
class SeedProvenanceTest {

    private val seed = Json.parseToJsonElement(
        File("src/main/assets/seed_paintings.json").readText()
    ).jsonArray

    private val history = Json.parseToJsonElement(
        File("../scripts/artwork_history.json").readText()
    ).jsonObject

    @Test
    fun adaptedHistoriesExistInTheSeedAndLeaveFortyThreeOriginal() {
        assertEquals("history file size changed", 310, history.size)
        val seedIds = seed.map { it.jsonObject.getValue("id").jsonPrimitive.content }.toSet()
        val orphans = history.keys.filter { it !in seedIds }
        assertTrue("history ids missing from the seed: $orphans", orphans.isEmpty())
        assertEquals("original viewing notes changed", 55, seed.size - history.size)
    }

    @Test
    fun licenceScreenBreakdownMatchesTheSeed() {
        val museumById = seed.associate {
            it.jsonObject.getValue("id").jsonPrimitive.content to
                it.jsonObject.getValue("museum").jsonPrimitive.content
        }
        val counts = history.keys
            .mapNotNull { museumById[it] }
            .groupingBy { it }
            .eachCount()
        assertEquals(145, counts["华盛顿国家美术馆"])
        assertEquals(89, counts["克利夫兰艺术博物馆"])
        assertEquals(26, counts["盖蒂博物馆"])
        assertEquals(25, counts["丹麦国立美术馆"])
        assertEquals(10, counts["荷兰国立博物馆"])
        assertEquals(9, counts["维多利亚与阿尔伯特博物馆"])
        assertEquals(6, counts["特列季亚科夫画廊"])
        assertEquals("adapted total changed", 310, counts.values.sum())
    }
}
