package com.dailymasterpiece.app.widget

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Widget strings. Kept free of Android types so the formatting (and in
 * particular the Chinese weekday name) can be unit-tested on the JVM.
 */
internal object WidgetCopy {
    private val DATE = DateTimeFormatter.ofPattern("MM/dd")
    private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.SIMPLIFIED_CHINESE)
    private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")
    private val DAY_CLOCK = DateTimeFormatter.ofPattern("MM/dd")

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

    /**
     * The line printed on the photo panel while there is no painting.
     *
     * An empty string means "the painting is there, say nothing". Anything
     * else is a short verdict plus when it happened: on a panel that is
     * already showing the gallery placeholder, "取图超时 · 21:44" turns a
     * silent failure into something the reader — and the next bug report —
     * can act on. Kept under ~16 characters so 4x2 never clips it.
     */
    fun fetchStatus(
        state: WidgetFetchState?,
        detail: String,
        atMillis: Long,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = when (state) {
        null, WidgetFetchState.FETCHING -> "取图中…"
        WidgetFetchState.READY -> ""
        WidgetFetchState.OFFLINE -> "无网络 · 待联网"
        WidgetFetchState.TIMEOUT -> "取图超时 · ${stamp(atMillis, nowMillis, zone)}"
        WidgetFetchState.HTTP -> "取图失败 ${detail.ifBlank { "HTTP" }} · ${stamp(atMillis, nowMillis, zone)}"
        WidgetFetchState.NOT_IMAGE -> "图片无法解码 · ${stamp(atMillis, nowMillis, zone)}"
        WidgetFetchState.ERROR -> "取图失败 · ${stamp(atMillis, nowMillis, zone)}"
    }

    /**
     * Time of day for something that happened today, the day itself otherwise.
     * A stale verdict has to look stale, or "取图超时 · 21:44" from yesterday
     * reads as a failure happening right now.
     */
    private fun stamp(atMillis: Long, nowMillis: Long, zone: ZoneId): String {
        if (atMillis <= 0L) return ""
        val at = Instant.ofEpochMilli(atMillis).atZone(zone)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        return if (at.toLocalDate() == now.toLocalDate()) at.format(CLOCK) else at.format(DAY_CLOCK)
    }
}
