package com.dailymasterpiece.app.domain
import java.time.LocalDate
/**
 * The year is a calendar, not a conveyor belt: row 0 is always New Year's Day
 * and row 364 is always New Year's Eve, so the fixed dates (solstices, solar
 * terms, Christmas Eve) keep their work in every edition of the year.
 */
object DailySelector {
    val ANCHOR_EPOCH_DAY: Long = LocalDate.of(2026, 1, 1).toEpochDay()
    /** 0-based position in the calendar year. In a leap year 29 February repeats
     *  28 February so that everything after it stays on its date. */
    fun dayIndex(epochDay: Long): Int {
        val date = LocalDate.ofEpochDay(epochDay)
        val day = date.dayOfYear
        val fixed = if (date.isLeapYear && day >= 60) day - 1 else day
        return fixed - 1 }
    fun paintingIndex(epochDay: Long, n: Int): Int {
        require(n > 0) { "painting dataset must not be empty (seed import incomplete)" }
        return dayIndex(epochDay) % n }
    fun poemIndex(epochDay: Long, n: Int): Int = paintingIndex(epochDay, n)
    fun issueLabel(epochDay: Long): Int = dayIndex(epochDay) + 1
}
