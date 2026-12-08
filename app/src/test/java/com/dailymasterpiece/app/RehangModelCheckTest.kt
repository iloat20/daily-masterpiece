package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.domain.DailySchedule
import com.dailymasterpiece.app.domain.Rehang
import com.dailymasterpiece.app.domain.RehangGuards
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * 有界模型检查：不去证明一年，而是把算法能见到的每一个年份都跑一遍，
 * 再逐条核对它答应过的事。365 个槽 × 16 年，状态空间小到可以穷举，
 * 比在这上面搭一套 TLA+ 更能说明问题。
 *
 * 最后一组是突变测试：把每条承诺各破坏一次，确认 [RehangGuards] 真的抓得住，
 * 而不是一个永远返回 null 的摆件。
 */
class RehangModelCheckTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val real: List<Painting> = json.decodeFromString(
        ListSerializer(Painting.serializer()),
        File("src/main/assets/seed_paintings.json").readText()
    )
    private val artists: List<String> = real.map { it.artist }

    @Test
    fun everyRehangYearKeepsTheFourPromises() {
        (2027..2042).forEach { year ->
            val order = DailySchedule.order(real, year)
            assertNull("$year: ${RehangGuards.violation(order, artists)}", RehangGuards.violation(order, artists))
        }
        assertNull("a normal year must not trip the guard", Rehang.lastViolation)
    }

    @Test
    fun theGuardCatchesADuplicatedWork() {
        val order = DailySchedule.order(real, 2027).toMutableList()
        val twin = order[20]
        order[10] = twin
        assertNotNull(RehangGuards.violation(order, artists))
    }

    @Test
    fun theGuardCatchesAMovedAnchor() {
        val order = DailySchedule.order(real, 2027).toMutableList()
        val anchor = order.indices.first { Rehang.isAnchor(it) }
        val partner = order.indices.first { !Rehang.isAnchor(it) }
        val held = order[anchor]
        order[anchor] = order[partner]
        order[partner] = held
        assertNotNull(RehangGuards.violation(order, artists))
    }

    @Test
    fun theGuardCatchesASeasonLeak() {
        val order = DailySchedule.order(real, 2027).toMutableList()
        val winter = order.indices.first { !Rehang.isAnchor(it) && Rehang.seasonAt(it) == Rehang.Season.WINTER }
        val summer = order.indices.first { !Rehang.isAnchor(it) && Rehang.seasonAt(it) == Rehang.Season.SUMMER }
        val held = order[winter]
        order[winter] = order[summer]
        order[summer] = held
        assertNotNull(RehangGuards.violation(order, artists))
    }

    @Test
    fun theGuardCatchesTwoDaysOfTheSamePainter() {
        val order = DailySchedule.order(real, 2027).toMutableList()
        val slots = order.indices.filter { !Rehang.isAnchor(it) && !Rehang.isAnchor(it + 1) }
        val slot = slots.first()
        // 把同一位画家的另一幅搬到第二天，制造连排。
        val painter = artists[order[slot]]
        val samePainter = real.indices.first { it != order[slot] && real[it].artist == painter }
        val current = order[slot + 1]
        val holder = order.indexOf(samePainter)
        order[slot + 1] = samePainter
        if (holder >= 0 && holder != slot + 1) order[holder] = current
        assertNotNull(RehangGuards.violation(order, artists))
    }

    @Test
    fun aLaterSuccessfulOrderClearsTheEarlierViolation() {
        // 全是同一位画家的池必然被守卫拒绝；下一年正常重挂成功后，
        // 诊断字段不能还留着上一次的失败原因。
        val allSamePainter = real.map { it.copy(artist = "同一位画家") }
        DailySchedule.order(allSamePainter, 2027)
        assertNotNull(Rehang.lastViolation)
        DailySchedule.order(real, 2028)
        assertNull("a successful rehang clears the diagnostic", Rehang.lastViolation)
    }

    @Test
    fun theGuardRejectsAnOrderOfTheWrongLength() {
        assertNotNull(RehangGuards.violation(emptyList(), artists))
        assertEquals(real.size, artists.size)
    }
}
