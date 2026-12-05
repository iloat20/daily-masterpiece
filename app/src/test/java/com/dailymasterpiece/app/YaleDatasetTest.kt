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

/** Guards the bundled 24-work Yale fallback index against a bad regeneration. */
class YaleDatasetTest {

    private val works = Json
        .parseToJsonElement(File("src/main/assets/yale_24.json").readText())
        .jsonArray

    @Test
    fun indexKeepsItsCuratedSize() {
        assertEquals(24, works.size)
    }

    @Test
    fun everyWorkHasAPublicIiifImageAtBothSizes() {
        val ids = HashSet<String>(works.size)
        for (element in works) {
            val o = element.jsonObject
            val id = o["id"]!!.jsonPrimitive.content
            assertTrue("duplicate Yale id $id", ids.add(id))
            assertTrue("blank title for $id", o["title"]!!.jsonPrimitive.content.isNotBlank())
            assertTrue("blank artist for $id", o["artist"]!!.jsonPrimitive.content.isNotBlank())
            val image = o["image"]!!.jsonPrimitive.content
            val print = o["print"]!!.jsonPrimitive.content
            assertTrue("bad image for $id: $image", image.startsWith("https://images.collections.yale.edu/iiif/2/"))
            assertTrue("bad print for $id: $print", print.contains("/!2400,2400/"))
            assertFalse("unresolved manifest URL for $id", image.contains("/full/full/"))
        }
    }
}
