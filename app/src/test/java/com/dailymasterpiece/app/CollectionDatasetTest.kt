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
 * The shipped collections (scripts/build_collections.mjs) promise a thread, a
 * size and a date order. A bad roster would quietly empty one of them.
 */
class CollectionDatasetTest {

    private val collections = Json
        .parseToJsonElement(File("src/main/assets/collections.json").readText())
        .jsonArray

    @Test
    fun thereAreEnoughThemesToBrowse() {
        assertTrue("only ${collections.size} collections", collections.size >= 4)
    }

    @Test
    fun eachCollectionIsWorthOpening() {
        for (element in collections) {
            val collection = element.jsonObject
            val title = collection["title"]!!.jsonPrimitive.content
            val note = collection["note"]!!.jsonPrimitive.content
            val works = collection["works"]!!.jsonArray
            assertTrue("$title is too small (${works.size})", works.size >= 20)
            assertTrue("$title has no curatorial note", note.length >= 40)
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
