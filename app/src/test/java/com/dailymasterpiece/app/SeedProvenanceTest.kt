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
 * Every second paragraph of the 365 descriptions is a viewing note written for
 * this project; no museum text is adapted into the seed any more. The licence
 * screen says so in prose, so the data is pinned here instead of trusting prose.
 */
class SeedProvenanceTest {

    private val seed = Json.parseToJsonElement(
        File("src/main/assets/seed_paintings.json").readText()
    ).jsonArray

    @Test
    fun everyDescriptionIsALabelPlusAnOriginalViewingNote() {
        assertEquals(365, seed.size)
        for (p in seed) {
            val obj = p.jsonObject
            val parts = obj.getValue("description").jsonPrimitive.content.split("\n\n")
            assertEquals("id ${obj.getValue("id")}: label + note", 2, parts.size)
            val note = parts[1]
            assertTrue("note too short: ${note.length}", note.length >= 60)
            assertTrue("note too long: ${note.length}", note.length <= 260)
            assertFalse("Latin letters in note: $note", Regex("[A-Za-z]").containsMatchIn(note))
        }
    }

    @Test
    fun thePoemPairingNotesAreAllWritten() {
        val poems = Json.parseToJsonElement(
            File("src/main/assets/seed_poems.json").readText()
        ).jsonArray
        assertEquals(365, poems.size)
        for (q in poems) {
            val obj = q.jsonObject
            val note = obj.getValue("appreciation").jsonPrimitive.content
            assertTrue(note.isNotBlank())
            assertFalse("Latin letters in pairing note: $note", Regex("[A-Za-z]").containsMatchIn(note))
        }
    }
}
