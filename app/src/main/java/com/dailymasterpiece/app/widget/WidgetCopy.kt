package com.dailymasterpiece.app.widget
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
internal object WidgetCopy {
    private val DATE = DateTimeFormatter.ofPattern("MM/dd")
    private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.SIMPLIFIED_CHINESE)
    private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")
    fun date(day: LocalDate): String = day.format(DATE)
    fun weekday(day: LocalDate): String = day.format(WEEKDAY)
    fun quoted(title: String): String {
        val clean = title.trim()
        return if (clean.isEmpty()) "" else "“$clean”" }
    fun credit(artist: String, year: String): String =
        listOf(artist.trim(), year.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
    fun fetchStatus( state: WidgetFetchState?, detail: String, atMillis: Long, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault(),
    ): String = when (state) {
        null, WidgetFetchState.FETCHING -> "取图中…"
        WidgetFetchState.READY -> ""
        WidgetFetchState.OFFLINE -> "无网络 · 待联网"
        WidgetFetchState.TIMEOUT -> "取图超时 · ${stamp(atMillis, nowMillis, zone)}"
        WidgetFetchState.HTTP -> "取图失败 ${detail.ifBlank { "HTTP" }} · ${stamp(atMillis, nowMillis, zone)}"
        WidgetFetchState.NOT_IMAGE -> "图片无法解码 · ${stamp(atMillis, nowMillis, zone)}"
        WidgetFetchState.ERROR -> "取图失败 · ${stamp(atMillis, nowMillis, zone)}" }
    private fun stamp(atMillis: Long, nowMillis: Long, zone: ZoneId): String {
        if (atMillis <= 0L) return ""
        val at = Instant.ofEpochMilli(atMillis).atZone(zone)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        return if (at.toLocalDate() == now.toLocalDate()) at.format(CLOCK) else at.format(DATE) } }
