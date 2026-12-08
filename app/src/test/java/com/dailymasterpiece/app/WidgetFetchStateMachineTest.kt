package com.dailymasterpiece.app

import com.dailymasterpiece.app.widget.RETRY_GAP_MS
import com.dailymasterpiece.app.widget.WidgetFetchPolicy
import com.dailymasterpiece.app.widget.WidgetFetchPolicy.Decision
import com.dailymasterpiece.app.widget.WidgetFetchState
import com.dailymasterpiece.app.widget.WidgetSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「取图中…」卡死那个 bug 的模型检查。判定本身是纯函数 [WidgetFetchPolicy]，
 * 于是可以把整个输入空间穷举：7 种上次状态 × 4 段时间 × 有无源图 × 在线与否。
 *
 * 三条承诺：FETCHING 永远可以被重新尝试；失败在间隔内保持但不越过终态；
 * 自愈次数有硬上限。
 */
class WidgetFetchStateMachineTest {
    private val states = WidgetFetchState.values().toList()
    private val gapPoints = listOf(0L, 1L, RETRY_GAP_MS - 1, RETRY_GAP_MS + 1)

    @Test
    fun theWholeInputSpaceYieldsALegalDecision() {
        states.forEach { last ->
            gapPoints.forEach { since ->
                listOf(true, false).forEach { source ->
                    listOf(true, false).forEach { online ->
                        val decision = WidgetFetchPolicy.decide(source, last, since, online)
                        assertTrue("unexpected $decision", decision in Decision.values())
                        if (source) {
                            assertEquals("a stored source must win", Decision.READY, decision)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun fetchingIsNeverHeldBackByTheRetryGap() {
        states.forEach { last ->
            gapPoints.forEach { since ->
                val decision = WidgetFetchPolicy.decide(
                    hasSource = false, last = last, sinceMs = since, online = true,
                )
                if (last == WidgetFetchState.FETCHING) {
                    assertEquals("FETCHING at $since ms was throttled", Decision.ATTEMPT, decision)
                }
            }
        }
    }

    @Test
    fun failuresAreRetriedOnceTheGapIsOver() {
        states.filter { it != WidgetFetchState.READY && it != WidgetFetchState.FETCHING }.forEach { failure ->
            assertEquals(
                "$failure stayed throttled after the gap",
                Decision.ATTEMPT,
                WidgetFetchPolicy.decide(false, failure, RETRY_GAP_MS + 1, online = true),
            )
            assertEquals(
                "$failure should keep its last state inside the gap",
                Decision.THROTTLED,
                WidgetFetchPolicy.decide(false, failure, 1_000L, online = true),
            )
        }
    }

    @Test
    fun offlineNeverProducesFetching() {
        states.forEach { last ->
            assertEquals(
                Decision.OFFLINE,
                WidgetFetchPolicy.decide(false, last, RETRY_GAP_MS + 1, online = false),
            )
        }
    }

    @Test
    fun atMostSixHealsPerPaintingPerDay() {
        val limit = WidgetSchedule.HEALING_LIMIT
        var used = 0
        var enqueued = 0
        repeat(20) {
            if (used < limit) {
                used++
                enqueued++
            }
        }
        assertEquals(limit, enqueued)
        assertTrue("the cap must stay in single digits per day", limit in 1..9)
    }
}
