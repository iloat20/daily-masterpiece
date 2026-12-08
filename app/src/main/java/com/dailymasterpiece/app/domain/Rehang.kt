package com.dailymasterpiece.app.domain
import com.dailymasterpiece.app.data.db.Painting
import java.time.LocalDate
import kotlin.random.Random
/**
 * The curated year is a base edition, not a fixed script. From 2027 on the app
 * re-hangs it by itself, offline: works are permuted inside their own season —
 * Dec–Feb, Mar–May, Jun–Aug, Sep–Nov — so a snow scene never lands in July and
 * a summer river never lands in Advent. The poem is bound to the painting by id,
 * so the pairing survives the move intact.
 *
 * Two things never move: the fixed dates (立冬, 大雪, 冬至, 平安夜, 跨年 keep
 * the works written for them), and the painters' pacing — the pass refuses to
 * put one painter on two consecutive days, which the hand-laid calendar also
 * avoids.
 */
object Rehang {
    /** Month/day pairs whose work is part of the calendar's meaning. */
    private val ANCHORS = setOf(11 to 7, 12 to 7, 12 to 21, 12 to 24, 12 to 31)
    private const val BASE_YEAR = 2026
    enum class Season(val label: String) { WINTER("冬"), SPRING("春"), SUMMER("夏"), AUTUMN("秋") }
    private fun dateAt(slot: Int): LocalDate = LocalDate.of(BASE_YEAR, 1, 1).plusDays(slot.toLong())
    private fun monthAt(slot: Int): Int = dateAt(slot).monthValue
    /** Season of a calendar slot (0 = 1 January). */
    fun seasonAt(slot: Int): Season = seasonOf(monthAt(slot))
    fun seasonOf(month: Int): Season = when (month) {
        12, 1, 2 -> Season.WINTER
        3, 4, 5 -> Season.SPRING
        6, 7, 8 -> Season.SUMMER
        else -> Season.AUTUMN
    }
    /** Slot 0 is 1 January, slot 364 is 31 December; the anchor set indexes the same way. */
    fun isAnchor(slot: Int): Boolean {
        val date = dateAt(slot)
        return (date.monthValue to date.dayOfMonth) in ANCHORS
    }
    /**
     * @return indices into [paintings], one per calendar slot. The base year
     * keeps the hand-laid order; later years are permuted, deterministically.
     */
    fun order(paintings: List<Painting>, year: Int): List<Int> {
        val n = paintings.size
        val identity = paintings.indices.toList()
        if (n == 0 || year <= BASE_YEAR) return identity
        // 诊断字段只说「最近这一次」：上一次别的池留下的原因必须清掉，
        // 否则一次失败会永远挂在那儿，看起来像新的一年也坏了。
        lastViolation = null
        val mutable = identity.toMutableList()
        (0 until n).groupBy { seasonOf(monthAt(it)) }.forEach { (_, slots) ->
            // Slots and the works standing in them move together; anchors stay put.
            val free = slots.filter { !isAnchor(it) }
            if (free.size <= 1) return@forEach
            val works = free.map { identity[it] }.toMutableList()
            shuffleInPlace(works, Random(seed(year, slots.first())))
            // No date carries the same picture two years running.
            works.indices.forEach { i ->
                if (works[i] == free[i]) {
                    val j = works.indices.firstOrNull { k -> k != i && works[k] != free[i] }
                    if (j != null) { val t = works[i]; works[i] = works[j]; works[j] = t }
                }
            }
            free.forEachIndexed { i, slot -> mutable[slot] = works[i] }
        }
        val repaired = repairAdjacentPainters(paintings, mutable).toMutableList()
        eliminateSameDates(repaired)
        // 运行时后置条件：置换、季节、固定日期、同画家不连排。算法已经被穷举测试
        // 证明满足；这里防的是以后某次“顺手优化”悄悄破坏其中一条。损坏时退回手排
        // 底版，日历照常走，只是这一年不重挂——比把冬天画挂进七月好。
        val violation = RehangGuards.violation(repaired, paintings.map { it.artist })
        if (violation != null) {
            lastViolation = violation
            return identity
        }
        return repaired
    }

    /** 最近一次被守卫拦下的原因，供诊断与测试读取；正常年份保持为 null。 */
    internal var lastViolation: String? = null
        private set
    /**
     * Swapping a fixed slot with any other slot of the same season always fixes
     * it without fixing the partner, because the partner receives a work whose
     * date is a different slot. Run last, so pacing cannot undo it.
     */
    private fun eliminateSameDates(order: MutableList<Int>) {
        order.indices.forEach { slot ->
            if (order[slot] != slot || isAnchor(slot)) return@forEach
            val season = seasonOf(monthAt(slot))
            val partner = order.indices.firstOrNull { other ->
                other != slot && !isAnchor(other) &&
                    order[other] != other && seasonOf(monthAt(other)) == season
            } ?: return@forEach
            val t = order[slot]; order[slot] = order[partner]; order[partner] = t
        }
    }
    private fun seed(year: Int, firstSlot: Int): Long =
        year.toLong() * 1_000_003L + firstSlot.toLong() * 7_919L + 20_260_101L
    private fun shuffleInPlace(list: MutableList<Int>, random: Random) {
        for (i in list.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val t = list[i]; list[i] = list[j]; list[j] = t
        }
    }
    /**
     * Swaps inside the same season until no two consecutive days share a painter.
     * Anchors are never moved; a pair that cannot be separated is left alone,
     * because slightly imperfect pacing beats a broken fixed date.
     */
    private fun repairAdjacentPainters(paintings: List<Painting>, order: MutableList<Int>): List<Int> {
        fun artist(slot: Int): String = paintings[order[slot]].artist
        var pass = 0
        while (pass < order.size) {
            pass++
            var swapped = false
            for (slot in 0 until order.lastIndex) {
                if (artist(slot) != artist(slot + 1)) continue
                if (isAnchor(slot) || isAnchor(slot + 1)) continue
                val season = seasonOf(monthAt(slot))
                val moved = order[slot + 1]
                val movedArtist = paintings[moved].artist
                var candidate = -1
                for (other in slot + 2 until order.size) {
                    if (isAnchor(other) || seasonOf(monthAt(other)) != season) continue
                    val incoming = paintings[order[other]].artist
                    // Neither partner may land back on the date it started from.
                    if (moved == other || order[other] == slot + 1) continue
                    if (incoming != artist(slot) && incoming != artist(other - 1) &&
                        incoming != artist(minOf(other + 1, order.lastIndex))
                    ) { candidate = other; break }
                }
                if (candidate < 0) {
                    // 向前找不到位置时再向后找：只靠前向搜索会让一对同画家
                    // 卡在季末（2027 的维米尔就是这样）而整年放弃修排。
                    for (other in slot - 1 downTo 0) {
                        if (isAnchor(other) || seasonOf(monthAt(other)) != season) continue
                        val incoming = paintings[order[other]].artist
                        if (moved == other || order[other] == slot + 1) continue
                        if (incoming == artist(slot)) continue
                        val right = if (slot + 2 <= order.lastIndex) artist(slot + 2) else null
                        if (incoming == right) continue
                        if (movedArtist == artist(other + 1)) continue
                        if (other > 0 && movedArtist == artist(other - 1)) continue
                        candidate = other; break
                    }
                }
                if (candidate < 0) continue
                order[slot + 1] = order[candidate]
                order[candidate] = moved
                swapped = true
            }
            if (!swapped) break
        }
        return order
    }
}
