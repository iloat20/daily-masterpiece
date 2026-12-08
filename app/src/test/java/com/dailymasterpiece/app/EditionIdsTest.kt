package com.dailymasterpiece.app

import com.dailymasterpiece.app.domain.EditionIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 年份编进主键之后，id 就是「哪一年的第几天」。这几个数一旦错了，
 * 收藏与历史会指向另一幅画，所以先钉死它们。
 */
class EditionIdsTest {
    @Test
    fun idsAreGloballyUniqueAcrossYears() {
        assertEquals(2026000, EditionIds.id(2026, 0))
        assertEquals(2027364, EditionIds.id(2027, 364))
        assertNotEquals(EditionIds.id(2026, 10), EditionIds.id(2027, 10))
    }

    @Test
    fun idsRoundTrip() {
        listOf(2026 to 0, 2026 to 364, 2027 to 180, 2034 to 364).forEach { (year, slot) ->
            assertEquals(year, EditionIds.yearOf(EditionIds.id(year, slot)))
            assertEquals(slot, EditionIds.slotOf(EditionIds.id(year, slot)))
        }
    }

    @Test
    fun slotStaysInsideACalendarYear() {
        assertEquals(365, EditionIds.SLOTS_PER_YEAR)
        assertTrue(EditionIds.slotOf(EditionIds.id(2026, 364)) in 0..364)
    }

    @Test
    fun aDayBelongsToItsCalendarYear() {
        assertEquals(2026, EditionIds.yearOfDay(LocalDate.of(2026, 12, 31).toEpochDay()))
        assertEquals(2027, EditionIds.yearOfDay(LocalDate.of(2027, 1, 1).toEpochDay()))
        assertEquals(2028, EditionIds.yearOfDay(LocalDate.of(2028, 2, 29).toEpochDay()))
    }
}
