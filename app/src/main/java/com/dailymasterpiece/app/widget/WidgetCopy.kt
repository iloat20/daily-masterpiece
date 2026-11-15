package com.dailymasterpiece.app.widget

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Widget strings. Kept free of Android types so the formatting (and in
 * particular the Chinese weekday name) can be unit-tested on the JVM.
 */
internal object WidgetCopy {
    private val DATE = DateTimeFormatter.ofPattern("MM/dd")
    private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.SIMPLIFIED_CHINESE)

    fun date(day: LocalDate): String = day.format(DATE)

    fun weekday(day: LocalDate): String = day.format(WEEKDAY)

    /** Titles are shown quoted, like a wall label: 「水边」 reads as 《水边》 on a screen. */
    fun quoted(title: String): String {
        val clean = title.trim()
        return if (clean.isEmpty()) "" else "“$clean”"
    }

    /**
     * Maker and date share one line, the way a museum label sets them:
     * 透纳 · 1835. Two rows became one, which is height the title needs.
     */
    fun credit(artist: String, year: String): String =
        listOf(artist.trim(), year.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
}
