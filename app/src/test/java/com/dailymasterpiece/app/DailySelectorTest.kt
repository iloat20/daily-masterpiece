package com.dailymasterpiece.app
import com.dailymasterpiece.app.domain.DailySelector
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
class DailySelectorTest {
    private val anchor = DailySelector.ANCHOR_EPOCH_DAY

    @Test fun theYearIsACalendar() {
        // Row 0 is New Year's Day, row 364 New Year's Eve; the next year starts over.
        assertEquals(0, DailySelector.paintingIndex(anchor, 365))
        assertEquals(364, DailySelector.paintingIndex(anchor + 364, 365))
        assertEquals(0, DailySelector.paintingIndex(anchor + 365, 365))
        assertEquals(334, DailySelector.paintingIndex(LocalDate.of(2027, 12, 1).toEpochDay(), 365))
        assertEquals(357, DailySelector.paintingIndex(LocalDate.of(2027, 12, 24).toEpochDay(), 365))
    }
    @Test fun leapDayRepeatsTheDayBeforeAndKeepsEveryLaterDate() {
        val feb28 = LocalDate.of(2028, 2, 28).toEpochDay()
        val feb29 = LocalDate.of(2028, 2, 29).toEpochDay()
        assertEquals(58, DailySelector.paintingIndex(feb28, 365))
        assertEquals(DailySelector.paintingIndex(feb28, 365), DailySelector.paintingIndex(feb29, 365))
        assertEquals(59, DailySelector.paintingIndex(LocalDate.of(2028, 3, 1).toEpochDay(), 365))
        assertEquals(357, DailySelector.paintingIndex(LocalDate.of(2028, 12, 24).toEpochDay(), 365))
    }
    @Test fun indexWrapsBySmallerDatasets() { assertEquals(5, DailySelector.paintingIndex(anchor + 65, 60)) }
    @Test fun preAnchorDaysStillResolve() { assertTrue(DailySelector.paintingIndex(anchor - 1, 60) in 0..59) }
    @Test fun poemPairsPainting() { assertEquals(DailySelector.paintingIndex(anchor + 12345, 60), DailySelector.poemIndex(anchor + 12345, 60)) }
    @Test fun issueLabelIsTheCalendarDay() {
        assertEquals(1, DailySelector.issueLabel(anchor))
        assertEquals(365, DailySelector.issueLabel(anchor + 364))
        assertEquals(1, DailySelector.issueLabel(anchor + 365))
        // 29 February repeats 28 February, and 1 March keeps its number.
        assertEquals(59, DailySelector.issueLabel(LocalDate.of(2028, 2, 29).toEpochDay()))
        assertEquals(60, DailySelector.issueLabel(LocalDate.of(2028, 3, 1).toEpochDay()))
        for (d in anchor - 400L..anchor + 400L) assertTrue(DailySelector.issueLabel(d) in 1..365)
    }
    @Test fun emptyDatasetIsRejectedInsteadOfDivideByZero() {
        assertThrows(IllegalArgumentException::class.java) { DailySelector.paintingIndex(anchor + 65, 0) }
        assertThrows(IllegalArgumentException::class.java) { DailySelector.paintingIndex(anchor + 65, -1) }
    }
}
