package com.dailymasterpiece.app

import com.dailymasterpiece.app.prewarm.DailyPrewarm
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyPrewarmTest {
    @Test
    fun planCoversTodayAndTheNextThreeDays() {
        val today = LocalDate.of(2026, 12, 31).toEpochDay()

        val plan = DailyPrewarm.plan(today)

        assertEquals(4, plan.size)
        assertEquals(today, plan.first())
        assertEquals(listOf(today, today + 1, today + 2, today + 3), plan)
        assertEquals(plan.size, plan.distinct().size)
    }

    @Test
    fun planCrossesTheYearBoundaryWithoutSkippingADay() {
        val today = LocalDate.of(2026, 12, 30).toEpochDay()

        val plan = DailyPrewarm.plan(today)

        assertEquals(
            listOf("2026-12-30", "2026-12-31", "2027-01-01", "2027-01-02"),
            plan.map { LocalDate.ofEpochDay(it).toString() },
        )
        assertTrue(plan.all { it >= today })
    }

    @Test
    fun planHonoursAnExplicitSmallerWindow() {
        val today = LocalDate.of(2026, 6, 1).toEpochDay()

        assertEquals(listOf(today), DailyPrewarm.plan(today, days = 1))
        assertEquals(listOf(today, today + 1), DailyPrewarm.plan(today, days = 2))
    }

    @Test
    fun planRejectsAnEmptyWindow() {
        assertThrows(IllegalArgumentException::class.java) { DailyPrewarm.plan(0L, days = 0) }
    }
}
