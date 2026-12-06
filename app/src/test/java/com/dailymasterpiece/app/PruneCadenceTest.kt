package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.PRUNE_INTERVAL_MS
import com.dailymasterpiece.app.data.repo.pruneIsDue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缓存裁剪节奏的回归测试。
 *
 * 原来的判据是 `now - lastPruneAt >= PRUNE_INTERVAL_MS`，两个值都是壁钟。
 * 时钟倒退一年之后这个差值为负，条件永远不成立，裁剪永久停摆、库只增不减。
 * 现在判据只吃单调值，壁钟怎么跳都碰不到它。
 */
class PruneCadenceTest {
    private val never = Long.MIN_VALUE

    @Test
    fun theFirstStoreAlwaysPrunes() {
        assertTrue(pruneIsDue(mono = 5_000L, last = never, intervalMs = PRUNE_INTERVAL_MS))
    }

    @Test
    fun aSecondStoreOneMillisecondLaterDoesNotPrune() {
        assertFalse(pruneIsDue(mono = 5_001L, last = 5_000L, intervalMs = PRUNE_INTERVAL_MS))
    }

    @Test
    fun exactlyOneIntervalLaterPrunesAgain() {
        assertTrue(pruneIsDue(mono = 5_000L + PRUNE_INTERVAL_MS, last = 5_000L, intervalMs = PRUNE_INTERVAL_MS))
    }

    /**
     * 壁钟倒退一年的场景：判据里没有任何壁钟参数，所以这个"倒退"根本传不进来。
     * 三次 store 各隔一个 interval，就该裁剪三次。
     */
    @Test
    fun aBackwardWallClockCannotStallTheCadence() {
        var last = never
        var mono = 86_400_000L
        var pruned = 0
        repeat(3) {
            if (pruneIsDue(mono, last, PRUNE_INTERVAL_MS)) {
                last = mono
                pruned++
            }
            mono += PRUNE_INTERVAL_MS
        }
        assertTrue("expected three prunes, got $pruned", pruned == 3)
    }

    /** 单调值被意外写成未来值（回绕/错源）时，宁可少裁剪也不能反复裁剪。 */
    @Test
    fun aFutureMonotonicStampSwallowsTheNextPruneInsteadOfFlapping() {
        assertFalse(pruneIsDue(mono = 1_000L, last = 9_000_000L, intervalMs = PRUNE_INTERVAL_MS))
    }
}
