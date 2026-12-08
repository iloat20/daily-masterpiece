package com.dailymasterpiece.app

import com.dailymasterpiece.app.domain.EditionIds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Guards the M2 dataset invariants so a bad asset edit fails the build. */
class SeedDatasetTest {
    private fun asset(name: String): String = File("src/main/assets/$name").readText()

    private fun array(name: String) = Json.parseToJsonElement(asset(name)).jsonArray

    @Test
    fun datasetContains365PaintingsAnd365Poems() {
        val p = array("seed_paintings.json")
        val q = array("seed_poems.json")
        assertEquals(365, p.size)
        assertEquals(365, q.size)
        p.forEachIndexed { i, e ->
            assertEquals(EditionIds.id(2026, i), e.jsonObject["id"]!!.jsonPrimitive.content.toInt())
        }
        q.forEachIndexed { i, e ->
            val id = EditionIds.id(2026, i)
            assertEquals(id, e.jsonObject["id"]!!.jsonPrimitive.content.toInt())
            assertEquals(id, e.jsonObject["pairIndex"]!!.jsonPrimitive.content.toInt())
        }
    }

    @Test
    fun everyPaintingHasMetadataAndAnImage() {
        val required = listOf("title", "titleEn", "artist", "year", "medium", "museum", "description", "commonsUrl")
        for (e in array("seed_paintings.json")) {
            val o = e.jsonObject
            for (k in required) {
                assertTrue("$k is empty for id ${o["id"]}", o[k]!!.jsonPrimitive.content.isNotBlank())
            }
            assertTrue("image url must be https", o["commonsUrl"]!!.jsonPrimitive.content.startsWith("https://"))
            assertTrue("missing dimensions for id ${o["id"]}", o["imageWidth"]!!.jsonPrimitive.content.toInt() > 0)
        }
    }

    @Test
    fun poemLinesAndImageUrlsAreUnique() {
        val urls = array("seed_paintings.json").map { it.jsonObject["commonsUrl"]!!.jsonPrimitive.content }.toSet()
        val lines = array("seed_poems.json").map { it.jsonObject["line"]!!.jsonPrimitive.content }.toSet()
        assertEquals(365, urls.size)
        assertEquals(365, lines.size)
    }

    @Test
    fun metMirrorContainsVerifiedCommonsMappings() {
        val mirror = Json.parseToJsonElement(asset("met_mirror.json")).jsonObject
        assertTrue("mirror should contain verified Met highlights", mirror.size >= 6)
        for ((id, url) in mirror) {
            assertTrue("mirror key must be a numeric objectID: $id", id.all { it.isDigit() })
            assertTrue(
                "mirror url must be a Commons original: $id",
                url.jsonPrimitive.content.startsWith("https://upload.wikimedia.org/")
            )
        }
    }

    @Test
    fun descriptionsReadLikeWallLabels() {
        val seen = HashSet<String>()
        for (e in array("seed_paintings.json")) {
            val o = e.jsonObject
            val id = o["id"]!!.jsonPrimitive.content
            val text = o["description"]!!.jsonPrimitive.content
            // A label plus a looking note; the old copy was a single 40-char
            // metadata line and read like a database row.
            assertTrue("description too short for id $id (${text.length})", text.length >= 90)
            assertTrue("description has no paragraph break for id $id", text.contains("\n\n"))
            assertTrue("duplicate description for id $id", seen.add(text))
        }
    }
}
