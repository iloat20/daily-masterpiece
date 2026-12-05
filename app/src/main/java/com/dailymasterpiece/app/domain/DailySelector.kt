package com.dailymasterpiece.app.domain
import java.time.LocalDate
object DailySelector {
    val ANCHOR_EPOCH_DAY: Long = LocalDate.of(2026, 1, 1).toEpochDay()
    fun paintingIndex(epochDay: Long, n: Int): Int {
        require(n > 0) { "painting dataset must not be empty (seed import incomplete)" }
        return ((((epochDay - ANCHOR_EPOCH_DAY) % n) + n) % n).toInt() }
    fun poemIndex(epochDay: Long, n: Int): Int = paintingIndex(epochDay, n)
    fun issueLabel(epochDay: Long): Int =
        ((((epochDay - ANCHOR_EPOCH_DAY) % 365) + 365) % 365).toInt() + 1 }
