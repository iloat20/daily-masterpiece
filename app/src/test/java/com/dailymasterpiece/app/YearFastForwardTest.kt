package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.data.repo.DailyRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/**
 * 一年快进：把 365 天一次算完，验证策展契约。
 *
 * 这不是性能测试——它跑在毫秒级。它验证的是"把时钟交给调用方"之后
 * 才可能被断言的东西：一整年的每一天都不同、诗与画严格一比一、
 * 期号正好铺满 1..365。
 */
class YearFastForwardTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val anchor = LocalDate.of(2027, 1, 1)

    private fun clockAt(date: LocalDate): Clock =
        Clock.fixed(date.atStartOfDay(zone).toInstant(), zone)

    private fun painting(i: Int) =
        Painting(i, "t$i", "en", "a", "ae", "y", "m", "s", "mus", "d", "acc", "油画", "desc", "url", 1, 1, 1)

    private fun poem(i: Int) = Poem(i, "line", "唐", "李白", "t", "note", i)

    private fun ready() = CompletableDeferred<Unit>().apply { complete(Unit) }

    @Test
    fun aFullYearYields365DistinctPaintingsWithMatchingPoems() = runBlocking {
        val paintings = (0 until 365).map(::painting)
        val poems = (0 until 365).map(::poem)
        val repo = DailyRepository(
            FakePaintings(paintings), FakePoems(poems), FakeHistory(), ready(), clock = clockAt(anchor),
        )

        val start = anchor.toEpochDay()
        val picks = repo.picks((0L until 365L).map { start + it })

        assertEquals(365, picks.size)
        assertEquals("每一天都必须是不同的画", 365, picks.map { it.painting.id }.distinct().size)
        assertEquals("每一天都必须是不同的诗", 365, picks.map { it.poem.pairIndex }.distinct().size)
        assertEquals("期号应正好铺满 1..365", (1..365).toSet(), picks.map { it.issue }.toSet())
        picks.forEach { pick ->
            assertEquals("诗与画必须同 id 配对：day ${pick.epochDay}", pick.painting.id, pick.poem.pairIndex)
        }
    }

    /** 同一 epochDay 必须永远算出同一件作品——否则"回溯某一天"会漂移。 */
    @Test
    fun theSameDayAlwaysResolvesToTheSamePainting() = runBlocking {
        val paintings = (0 until 365).map(::painting)
        val poems = (0 until 365).map(::poem)
        val repo = DailyRepository(
            FakePaintings(paintings), FakePoems(poems), FakeHistory(), ready(), clock = clockAt(anchor),
        )

        val day = anchor.plusDays(200).toEpochDay()
        val first = repo.pickFor(day)
        val second = repo.pickFor(day)
        assertEquals(first.painting.id, second.painting.id)
        assertEquals(first.poem.pairIndex, second.poem.pairIndex)
        assertEquals(first.issue, second.issue)
    }
}
