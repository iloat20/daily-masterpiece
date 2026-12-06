package com.dailymasterpiece.app

import com.dailymasterpiece.app.notify.NO_ANNOUNCEMENT
import com.dailymasterpiece.app.notify.shouldAnnounce
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 推送幂等键的回归测试。
 *
 * 原来的键是「日历日」：`prefs[last_day] == today`。
 * 把时钟往回拨过零点，today 变回昨天，守卫失效，同一幅画的推送会发第二次。
 * 现在键是作品 id，判据里没有日期参数，时钟怎么跳都碰不到它。
 */
class AnnounceOnceTest {
    @Test
    fun theFirstAnnouncementAlwaysGoesOut() {
        assertTrue(shouldAnnounce(lastAnnouncedId = NO_ANNOUNCEMENT, paintingId = 0))
    }

    @Test
    fun paintingZeroIsNotMistakenForNeverAnnounced() {
        assertTrue(shouldAnnounce(lastAnnouncedId = NO_ANNOUNCEMENT, paintingId = 0))
        assertFalse(shouldAnnounce(lastAnnouncedId = 0, paintingId = 0))
    }

    @Test
    fun theSamePaintingIsNeverAnnouncedTwice() {
        assertFalse(shouldAnnounce(lastAnnouncedId = 318, paintingId = 318))
    }

    @Test
    fun theNextDayDifferentPaintingStillGoesOut() {
        assertTrue(shouldAnnounce(lastAnnouncedId = 318, paintingId = 319))
    }

    /**
     * 时钟回拨场景：判据签名里没有任何日期，所以"今天变回昨天"这个变化传不进来。
     * 无论把日期挪到哪一天，同一件作品都还是不该再播报。
     */
    @Test
    fun aClockRewindCannotResurrectTheSamePainting() {
        val announced = 318
        // 模拟连续若干次"日期变了但作品没变"的调用。
        repeat(3) {
            assertFalse(shouldAnnounce(lastAnnouncedId = announced, paintingId = announced))
        }
    }
}
