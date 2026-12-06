package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.FavoritesRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/**
 * 时间缝的回归测试。
 *
 * 这三条断言盯的不是"现在几点"，而是"这个类有没有自己的时钟"：
 * 一旦某个实现偷偷回到 LocalDate.now() / System.currentTimeMillis()，
 * 用 2031 年的固定时钟就会立刻对不上，而不是等到某天午夜才偶发。
 */
class ClockSeamTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun clockAt(date: String): Clock =
        Clock.fixed(LocalDate.parse(date).atStartOfDay(zone).toInstant(), zone)

    private fun painting(i: Int) =
        Painting(i, "t$i", "en", "a", "ae", "y", "m", "s", "mus", "d", "acc", "油画", "desc", "url", 1, 1, 1)

    private fun ready() = CompletableDeferred<Unit>().apply { complete(Unit) }

    @Test
    fun todayComesFromTheInjectedClockNotFromTheSystem() = runBlocking {
        val clock = clockAt("2031-07-04")
        val repo = DailyRepository(
            FakePaintings(listOf(painting(0))), FakePoems(emptyList()), FakeHistory(), ready(), clock = clock,
        )
        assertEquals(LocalDate.parse("2031-07-04").toEpochDay(), repo.todayEpochDay())
    }

    /** markViewed 曾经直接写 System.currentTimeMillis()，绕过了自己的 clock。 */
    @Test
    fun viewedAtIsStampedByTheSameClock() = runBlocking {
        val clock = clockAt("2031-07-04")
        val history = FakeHistory()
        val repo = DailyRepository(
            FakePaintings(listOf(painting(0))), FakePoems(emptyList()), history, ready(), clock = clock,
        )
        repo.markViewed(5L, 0)
        assertEquals(clock.millis(), history.map.getValue(5L).viewedAt)
    }

    @Test
    fun favoriteSavedAtUsesTheInjectedClock() = runBlocking {
        val clock = clockAt("2031-07-04")
        val dao = FakeFavoriteDao()
        val repo = FavoritesRepository(FakePaintings(listOf(painting(0))), dao, clock)

        repo.toggle(0)
        assertEquals(clock.millis(), dao.stored.single().savedAt)
    }
}
