package com.dailymasterpiece.app.data.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JUnit coverage for the download size cap judgment; no Android/IO involved. */
class MediaStoreSaverCapTest {
    private val cap = 64L * 1024 * 1024

    @Test
    fun declaredLengthOverCapIsRejected() {
        assertTrue(exceedsDownloadCap(written = 0L, declared = cap + 1, cap = cap))
    }

    @Test
    fun accumulatedWrittenOverCapIsRejected() {
        assertTrue(exceedsDownloadCap(written = cap + 1, declared = null, cap = cap))
    }

    @Test
    fun unknownLengthReliesOnAccumulatedWritten() {
        // chunked / missing Content-Length: only the byte counter can gate it.
        assertTrue(exceedsDownloadCap(written = cap + 1, declared = null, cap = cap))
        assertFalse(exceedsDownloadCap(written = cap - 1, declared = null, cap = cap))
    }

    @Test
    fun exactlyAtCapIsAllowed() {
        assertFalse(exceedsDownloadCap(written = cap, declared = cap, cap = cap))
        assertFalse(exceedsDownloadCap(written = cap, declared = null, cap = cap))
    }

    @Test
    fun belowCapIsAllowed() {
        assertFalse(exceedsDownloadCap(written = 10L, declared = 100L, cap = cap))
    }
}
