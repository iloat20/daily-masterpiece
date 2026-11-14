package com.dailymasterpiece.app
import com.dailymasterpiece.app.domain.DailySelector
import org.junit.Assert.*
import org.junit.Test
class DailySelectorTest {
    private val anchor = DailySelector.ANCHOR_EPOCH_DAY

    @Test fun indexWrapsByN() { assertEquals(0, DailySelector.paintingIndex(anchor, 60)); assertEquals(5, DailySelector.paintingIndex(anchor + 65, 60)) }
    @Test fun negativeEpochDayNonNegative() { assertTrue(DailySelector.paintingIndex(anchor - 1, 60) in 0..59) }
    @Test fun preAnchorDaysStillResolve() { assertEquals(59, DailySelector.paintingIndex(anchor - 1, 60)) }
    @Test fun poemPairsPainting() { assertEquals(DailySelector.paintingIndex(anchor + 12345, 60), DailySelector.poemIndex(anchor + 12345, 60)) }
    @Test fun issueLabelInRange() { for (d in anchor - 400L..anchor + 400L) assertTrue(DailySelector.issueLabel(d) in 1..365) }
    @Test fun issueLabelKnown() { assertEquals(1, DailySelector.issueLabel(anchor)); assertEquals(365, DailySelector.issueLabel(anchor + 364)) }
    @Test fun yearlyCycleRestarts() {
        // 2026-12-31 is issue 365; 2027-01-01 opens the next edition at issue 1.
        assertEquals(365, DailySelector.issueLabel(anchor + 364))
        assertEquals(1, DailySelector.issueLabel(anchor + 365))
        assertEquals(DailySelector.issueLabel(anchor), DailySelector.issueLabel(anchor + 365))
    }
    @Test fun issueLabelAtEpochZero() {
        // Before the anchor the label counts backwards: epoch 0 (1970-01-01)
        // sits 14 days short of the 56-year mark, i.e. issue 352.
        assertEquals(352, DailySelector.issueLabel(0))
    }
    @Test fun emptyDatasetIsRejectedInsteadOfDivideByZero() {
        assertThrows(IllegalArgumentException::class.java) { DailySelector.paintingIndex(anchor + 65, 0) }
        assertThrows(IllegalArgumentException::class.java) { DailySelector.paintingIndex(anchor + 65, -1) }
    }
}
