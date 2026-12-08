package com.dailymasterpiece.app

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The shipped exhibitions (scripts/build_seasonal_collections.mjs) promise a
 * seasonal subject per month — snow in January, harvest in August, nativities
 * in December — and no painting hung twice anywhere in the year. Each room
 * hangs a fixed number of works spread across the centuries, so the asset has
 * to earn the claims that are still hard: every show has a subject, a note, a
 * credit, and at least one picture.
 */
class CollectionDatasetTest {

    private val collections = Json
        .parseToJsonElement(File("src/main/assets/collections.json").readText())
        .jsonArray

    private fun works(element: kotlinx.serialization.json.JsonElement) =
        element.jsonObject["works"]!!.jsonArray

    @Test
    fun oneExhibitionPerMonth() {
        assertEquals(12, collections.size)
        val months = collections.map { it.jsonObject["month"]!!.jsonPrimitive.content.toInt() }
        assertEquals((1..12).toList(), months.sorted())
        val ids = collections.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun eachThemedHangHasItsOwnSubjectAndAtLeastOneWork() {
        for (element in collections) {
            val collection = element.jsonObject
            val title = collection["title"]!!.jsonPrimitive.content
            // "文艺复兴：人回到画面中央" — a named subject, not a vague label.
            assertTrue("$title has no explicit subject", title.contains("："))
            val parts = title.split("：")
            assertTrue("$title has an empty subject", parts[0].trim().length >= 2)
            assertTrue("$title has no subtitle", parts.getOrNull(1).orEmpty().trim().length >= 4)
            assertTrue("$title has no curatorial note", collection["note"]!!.jsonPrimitive.content.length >= 40)
            assertTrue("$title has no curatorial line", collection["tagline"]!!.jsonPrimitive.content.length >= 4)
            assertTrue("$title has no cross-collection credit", collection["credit"]!!.jsonPrimitive.content.isNotBlank())
            // No quota: a room may hang a single work — a one-picture show — but
            // an empty room means the theme no longer matches the catalogue.
            assertTrue("$title hangs no works", works(element).isNotEmpty())
        }
    }

    @Test
    fun worksCarryTitleArtistAndImage() {
        for (element in collections) {
            val collection = element.jsonObject
            val ids = HashSet<String>()
            for (work in works(element)) {
                val w = work.jsonObject
                val id = w["id"]!!.jsonPrimitive.content
                assertTrue("duplicate $id", ids.add(id))
                assertTrue("blank title $id", w["title"]!!.jsonPrimitive.content.isNotBlank())
                assertTrue("blank artist $id", w["artist"]!!.jsonPrimitive.content.isNotBlank())
                val image = w["image"]!!.jsonPrimitive.content
                assertTrue("non-https image $id", image.startsWith("https://"))
                // upload.wikimedia.org is unreachable on the build machine and
                // was the reason the old November show rendered all black.
                assertFalse("unreachable Commons image $id", image.contains("upload.wikimedia.org"))
                val year = w["year"]!!.jsonPrimitive.content.toInt()
                assertTrue("implausible year $id ($year)", year in 700..2100)
            }
        }
    }

    @Test
    fun noWorkAppearsTwiceAcrossTheYear() {
        val all = collections.flatMap { works(it).map { w -> w.jsonObject } }
        val images = all.map { it["image"]!!.jsonPrimitive.content }
        val ids = all.map { it["id"]!!.jsonPrimitive.content }
        val labels = all.map {
            it["artist"]!!.jsonPrimitive.content + "|" + it["title"]!!.jsonPrimitive.content
        }
        assertEquals("a picture is hung in two shows", all.size, images.toSet().size)
        assertEquals("a work id is reused", all.size, ids.toSet().size)
        assertEquals("the same artist+title appears twice", all.size, labels.toSet().size)
    }

    @Test
    fun everyWorkIsSignedByANamedArtist() {
        val generic = Regex(
            "unknown|anonymous|佚名|^(american|french|italian|dutch|flemish|german|british|english|spanish)\\b|" +
                "\\bafter\\b|follower|workshop|studio of|copy after|manner of|attributed to|" +
                "circle of|imitator|^style of|assistant of|and studio",
            RegexOption.IGNORE_CASE
        )
        for (element in collections) {
            val title = element.jsonObject["title"]!!.jsonPrimitive.content
            val artists = works(element).map {
                it.jsonObject["artist"]!!.jsonPrimitive.content
            }
            for (artist in artists) {
                assertFalse("$title hangs an anonymous work ($artist)", generic.containsMatchIn(artist))
            }
            // A room must not turn into a one-artist survey either.
            assertTrue("$title is too narrow (${artists.toSet().size} artists)", artists.toSet().size >= 8)
        }
    }

    @Test
    fun collectionsAreOrderedByDate() {
        // The screen says 按创作年代排列; the asset has to earn that claim.
        for (element in collections) {
            val years = works(element).map { it.jsonObject["year"]!!.jsonPrimitive.content.toInt() }
            assertEquals(
                element.jsonObject["title"]!!.jsonPrimitive.content + " is out of order",
                years.sorted(),
                years
            )
        }
    }
}
