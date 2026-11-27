package com.dailymasterpiece.app

import com.dailymasterpiece.app.widget.widgetPickIsFresh
import com.dailymasterpiece.app.widget.widgetPrewarmIsFresh
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A widget pick is identified by the day **and** the dataset that produced it.
 *
 * 2.12 replaced 40 of the 365 paintings. The panel kept the same-day record
 * because only the date was checked, so it showed a painting the app no longer
 * picked for that date until the next midnight. These two predicates are the
 * fix: a cached record survives a render only when both the day and the stamp
 * still match.
 */
class WidgetSnapshotTest {

    private val day = 2026_11_27L // 2026-11-27, the day 2.12 was installed
    private val stamp16 = "16:9f2c" // last digest of 2.11
    private val stamp17 = "17:c17c" // 2.12 assets, imported after the update

    @Test
    fun pickStaysFreshWithinTheSameDayAndDataset() {
        assertTrue(widgetPickIsFresh(day, stamp17, day, stamp17))
    }

    @Test
    fun pickGoesStaleWhenTheReleaseShipsAnotherDataset() {
        // Same date, new APK: the day matches but the stamp does not.
        assertFalse(widgetPickIsFresh(day, stamp16, day, stamp17))
    }

    @Test
    fun pickGoesStaleWhenTheDayRollsOver() {
        assertFalse(widgetPickIsFresh(day, stamp17, day + 1, stamp17))
    }

    @Test
    fun prewarmStaysFreshForTomorrowOnly() {
        assertTrue(widgetPrewarmIsFresh(day + 1, stamp17, day + 1, stamp17))
        assertFalse(widgetPrewarmIsFresh(day, stamp17, day + 1, stamp17))
    }

    @Test
    fun prewarmGoesStaleWhenTheDatasetChanges() {
        // The evening pre-warm was computed from 2.11; midnight must not adopt
        // its `next_` file as the 2.12 painting just because the day matches.
        assertFalse(widgetPrewarmIsFresh(day + 1, stamp16, day + 1, stamp17))
    }
}
