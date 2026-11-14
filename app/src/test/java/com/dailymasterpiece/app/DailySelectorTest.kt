package com.dailymasterpiece.app
import com.dailymasterpiece.app.domain.DailySelector
import org.junit.Assert.*
import org.junit.Test
class DailySelectorTest {
    @Test fun indexWrapsByN() { assertEquals(0, DailySelector.paintingIndex(60, 60)); assertEquals(5, DailySelector.paintingIndex(65, 60)) }
    @Test fun negativeEpochDayNonNegative() { assertTrue(DailySelector.paintingIndex(-1, 60) in 0..59) }
    @Test fun poemPairsPainting() { assertEquals(DailySelector.paintingIndex(12345, 60), DailySelector.poemIndex(12345, 60)) }
    @Test fun issueLabelInRange() { for (d in -400L..400L) assertTrue(DailySelector.issueLabel(d) in 1..365) }
    @Test fun issueLabelKnown() { assertEquals(1, DailySelector.issueLabel(0)); assertEquals(365, DailySelector.issueLabel(364)) }
    @Test fun emptyDatasetIsRejectedInsteadOfDivideByZero() {
        assertThrows(IllegalArgumentException::class.java) { DailySelector.paintingIndex(65, 0) }
        assertThrows(IllegalArgumentException::class.java) { DailySelector.paintingIndex(65, -1) }
    }
}