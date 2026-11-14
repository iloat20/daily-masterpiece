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
 * The shipped exhibitions (scripts/build_collections_v3.mjs) promise one
 * museum hang per month, a size and a date order. A bad roster would quietly
 * empty one of them.
 */
class CollectionDatasetTest {

    private val collections = Json
        .parseToJsonElement(File("src/main/assets/collections.json").readText())
        .jsonArray

    @Test
    fun oneExhibitionPerMonth() {
        assertEquals(12, collections.size)
        val months = collections.map { it.jsonObject["month"]!!.jsonPrimitive.content.toInt() }
        assertEquals((1..12).toList(), months.sorted())
    }

    @Test
    fun eachCollectionIsWorthOpening() {
        for (element in collections) {
            val collection = element.jsonObject
            val title = collection["title"]!!.jsonPrimitive.content
            val note = collection["note"]!!.jsonPrimitive.content
            val works = collection["works"]!!.jsonArray
            // A monthly hang reads as a real room: enough works for the wall,
            // the strip cards and a grid worth scrolling.
            assertTrue("$title is too small (${works.size})", works.size >= 7)
            assertTrue("$title has no curatorial note", note.length >= 40)
            val tagline = collection["tagline"]!!.jsonPrimitive.content
            assertTrue("$title has no curatorial line", tagline.length >= 4)
        }
    }

    @Test
    fun worksCarryTitleArtistAndImage() {
        for (element in collections) {
            val collection = element.jsonObject
            val ids = HashSet<String>()
            for (work in collection["works"]!!.jsonArray) {
                val w = work.jsonObject
                val id = w["id"]!!.jsonPrimitive.content
                assertTrue("duplicate $id", ids.add(id))
                assertTrue("blank title $id", w["title"]!!.jsonPrimitive.content.isNotBlank())
                assertTrue("blank artist $id", w["artist"]!!.jsonPrimitive.content.isNotBlank())
                assertTrue("blank image $id", w["image"]!!.jsonPrimitive.content.startsWith("https://"))
            }
        }
    }

    @Test
    fun collectionsAreOrderedByDate() {
        // The screen says 按创作年代排列; the asset has to earn that claim.
        for (element in collections) {
            val works = element.jsonObject["works"]!!.jsonArray
            val years = works.map { it.jsonObject["year"]!!.jsonPrimitive.content.toInt() }
            assertEquals(
                element.jsonObject["title"]!!.jsonPrimitive.content + " is out of order",
                years.sorted(),
                years
            )
        }
    }
}
