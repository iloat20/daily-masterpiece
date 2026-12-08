package com.dailymasterpiece.app.domain

import java.time.LocalDate

/**
 * 每天的画属于它所在的日历年，所以「年」必须编进主键：年份一段固定的数字区间，
 * 收藏与历史只存 id 也永远不会指到另一年的画。
 *
 * 1000 是每个年份的容量：365 天，加上留给特展等未来用途的余量，且不会跨年重叠。
 */
object EditionIds {
    const val BASE_YEAR = 2026
    const val SLOTS_PER_YEAR = 365
    private const val SPAN = 1000

    fun id(year: Int, slot: Int): Int {
        require(year >= BASE_YEAR) { "edition year $year predates $BASE_YEAR" }
        require(slot in 0 until SLOTS_PER_YEAR) { "slot $slot outside 0..${SLOTS_PER_YEAR - 1}" }
        return year * SPAN + slot
    }

    fun yearOf(id: Int): Int = id / SPAN

    fun slotOf(id: Int): Int = id % SPAN

    /** 某一天（epoch day）属于哪个日历年，闰日也按它真实所在的年份算。 */
    fun yearOfDay(epochDay: Long): Int = LocalDate.ofEpochDay(epochDay).year
}
