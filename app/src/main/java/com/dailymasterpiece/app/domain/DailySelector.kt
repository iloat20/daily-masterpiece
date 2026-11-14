package com.dailymasterpiece.app.domain
import java.time.LocalDate

object DailySelector {
    /**
     * 2026-01-01 — the dataset's day one. Everything (painting index, issue
     * number) counts from here and wraps every 365 days, so 2027-01-01 opens
     * the next edition with issue 1 again. The dataset itself is rebuilt by
     * `scripts/build_v3_seed.mjs` once a year.
     */
    val ANCHOR_EPOCH_DAY: Long = LocalDate.of(2026, 1, 1).toEpochDay()

    fun paintingIndex(epochDay: Long, n: Int): Int {
        // An empty (or partially imported) dataset used to cause `% 0`
        // -> ArithmeticException. Fail with an actionable message instead.
        require(n > 0) { "painting dataset must not be empty (seed import incomplete)" }
        return ((((epochDay - ANCHOR_EPOCH_DAY) % n) + n) % n).toInt()
    }

    fun poemIndex(epochDay: Long, n: Int): Int = paintingIndex(epochDay, n)

    fun issueLabel(epochDay: Long): Int =
        ((((epochDay - ANCHOR_EPOCH_DAY) % 365) + 365) % 365).toInt() + 1
}
