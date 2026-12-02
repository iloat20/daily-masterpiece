package com.dailymasterpiece.app.data.repo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Tretyakov hall samples 24 of 1,763 works, so a specific canvas needs a
 * pin, not another shuffle. The pin must stay the museum's own 1882 replica
 * and must survive both the Chinese title and the English API title.
 */
class TretyakovHighlightsTest {
    @Test
    fun pinIsTheTretyakovReplicaOfTheDnieperNight() {
        assertEquals("tretyakov-10935", TretyakovHighlights.pinned.id)
        assertTrue(TretyakovHighlights.pinned.title.contains("第聂伯"))
        assertEquals("油画", TretyakovHighlights.pinned.category)
        assertTrue(TretyakovHighlights.pinned.imageUrl.startsWith("https://cdn.tretyakov.ru/"))
        assertTrue(TretyakovHighlights.pinned.printUrl.startsWith("https://cdn.tretyakov.ru/"))
    }

    @Test
    fun mergePinFirstAndDropsADuplicate() {
        val duplicate = TretyakovHighlights.pinned.copy(title = "Night On The Dnieper")
        val other = TretyakovHighlights.pinned.copy(id = "tretyakov-999", title = "Other")
        val merged = TretyakovHighlights.merge(listOf(other, duplicate), limit = 2)
        assertEquals(listOf(TretyakovHighlights.pinned.id, "tretyakov-999"), merged.map { it.id })
        assertEquals(TretyakovHighlights.pinned.title, merged.first().title)
    }

    @Test
    fun chineseAndEnglishQueriesMatchThePin() {
        listOf("第聂伯河上的月夜", "Dnieper", "dnipro", "Kuindzhi", "库因吉").forEach {
            assertTrue(it, TretyakovHighlights.matches(it))
        }
        assertFalse(TretyakovHighlights.matches("莫奈"))
        assertFalse(TretyakovHighlights.matches(""))
    }
}
