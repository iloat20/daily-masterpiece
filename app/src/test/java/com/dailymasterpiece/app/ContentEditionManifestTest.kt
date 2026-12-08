package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.content.ContentRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 一份 manifest 描述「哪几年有内容」。多写一年是允许的，写错一年
 * （2025、重复年份）必须整份拒收：宁可留在旧年，也不要装进半份内容。
 */
class ContentEditionManifestTest {
    private val sha = "a".repeat(64)

    private fun manifest(editions: String) = """
        {
          "version": 1700000000000,
          "paintings": {"url": "https://example.com/p.json", "sha256": "$sha"},
          "poems": {"url": "https://example.com/o.json", "sha256": "$sha"},
          "exhibitions": {"url": "https://example.com/e.json", "sha256": "$sha"}
          $editions
        }
    """.trimIndent()

    private fun edition(year: Int, version: Long = 1700000000000L) = """
        {"year": $year, "version": $version,
         "paintings": {"url": "https://example.com/$year/p.json", "sha256": "$sha"},
         "poems": {"url": "https://example.com/$year/o.json", "sha256": "$sha"}}
    """.trimIndent()

    @Test
    fun absentEditionsMeansTheOldSingleBundle() {
        val parsed = ContentRules.parseManifest(manifest(""))
        assertEquals(emptyList<Int>(), parsed!!.editions.map { it.year })
    }

    @Test
    fun editionsCarryTheirOwnYearAndVersion() {
        val parsed = ContentRules.parseManifest(manifest(""", "editions": [${edition(2026)}, ${edition(2027, 1700000000001L)}]"""))
        assertTrue(parsed != null)
        assertEquals(listOf(2026, 2027), parsed!!.editions.map { it.year })
        assertEquals(1700000000001L, parsed.editions.last().version)
    }

    @Test
    fun duplicateYearIsRefusedWhole() {
        val parsed = ContentRules.parseManifest(manifest(""", "editions": [${edition(2027)}, ${edition(2027)}]"""))
        assertNull(parsed)
    }

    @Test
    fun yearBeforeTheCalendarIsRefusedWhole() {
        val parsed = ContentRules.parseManifest(manifest(""", "editions": [${edition(2025)}]"""))
        assertNull(parsed)
    }
}
