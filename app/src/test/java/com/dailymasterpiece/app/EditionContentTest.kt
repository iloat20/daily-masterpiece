package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.EditionContent
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.domain.EditionIds
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 下载来的一年要么整版可信，要么整版不要：缺一天、错一年、诗对不上画，
 * 都会让日历在某个早晨静默地空一格。
 */
class EditionContentTest {
    private fun painting(slot: Int, year: Int = 2026) = Painting(
        id = EditionIds.id(year, slot),
        title = "t$slot", titleEn = "T$slot", artist = "a", artistEn = "A", year = "1900",
        medium = "oil", size = "1x1", museum = "m", department = "d", accession = "x",
        category = "c", description = "desc", commonsUrl = "https://example.com/$slot.jpg",
        imageWidth = 100, imageHeight = 100, imageBytes = 1000
    )

    private fun poem(slot: Int, year: Int = 2026, pair: Int = EditionIds.id(year, slot)) = Poem(
        id = EditionIds.id(year, slot), line = "l$slot", dynasty = "唐", author = "王维",
        title = "t", appreciation = "a", pairIndex = pair
    )

    private fun fullYear(year: Int) = (0 until EditionIds.SLOTS_PER_YEAR).map { painting(it, year) }

    private fun fullPoems(year: Int) = (0 until EditionIds.SLOTS_PER_YEAR).map { poem(it, year) }

    @Test
    fun aFullAlignedYearIsAccepted() {
        assertTrue(EditionContent.isValid(2026, fullYear(2026), fullPoems(2026)))
    }

    @Test
    fun aShortPoolIsRejected() {
        assertFalse(EditionContent.isValid(2026, fullYear(2026).dropLast(1), fullPoems(2026)))
    }

    @Test
    fun aPaintingFromAnotherYearIsRejected() {
        val mixed = fullYear(2026).dropLast(1) + painting(364, 2027)
        assertFalse(EditionContent.isValid(2026, mixed, fullPoems(2026)))
    }

    @Test
    fun aPoemPairedToAnotherPaintingIsRejected() {
        val poems = fullPoems(2026).dropLast(1) + poem(364, pair = EditionIds.id(2026, 0))
        assertFalse(EditionContent.isValid(2026, fullYear(2026), poems))
    }
}
