package com.dailymasterpiece.app

import com.dailymasterpiece.app.widget.FetchGate
import com.dailymasterpiece.app.widget.WIDGET_RENDER_VERSION
import com.dailymasterpiece.app.widget.WidgetFetchState
import com.dailymasterpiece.app.widget.backgroundDeferState
import com.dailymasterpiece.app.widget.backgroundFetchAllowed
import com.dailymasterpiece.app.widget.decideFetchGate
import com.dailymasterpiece.app.widget.keepWidgetCacheFile
import com.dailymasterpiece.app.widget.requireUnmeteredFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetImageStoreTest {
    private val v = WIDGET_RENDER_VERSION

    @Test
    fun keepsTheCurrentPaintingSourceAndCropButNotAnotherPainting() {
        assertTrue(keepWidgetCacheFile("src_7_v$v.img", 0L, 7))
        assertTrue(keepWidgetCacheFile("7_500x300_v$v.jpg", 0L, 7))
        assertTrue(keepWidgetCacheFile("next_9_v$v.img", 0L, 7))

        assertFalse(keepWidgetCacheFile("src_6_v$v.img", 0L, 7))
        assertFalse(keepWidgetCacheFile("6_500x300_v$v.jpg", 0L, 7))
    }

    @Test
    fun stalePartialFilesArePrunedEvenWhenTheyShareTheSourcePrefix() {
        val fresh = 9L * 60 * 1000
        val stale = 11L * 60 * 1000

        assertTrue(keepWidgetCacheFile("src_7_v$v.img.part", fresh, 7))
        assertTrue(keepWidgetCacheFile("src_7_v$v.img.part-app", fresh, 7))
        assertFalse("a killed process must not leave this forever", keepWidgetCacheFile("src_7_v$v.img.part", stale, 7))
        assertFalse(keepWidgetCacheFile("src_7_v$v.img.part-app", stale, 7))

        assertTrue(keepWidgetCacheFile("next_9_v$v.img.part", fresh, 7))
        assertFalse(keepWidgetCacheFile("next_9_v$v.img.part", stale, 7))
    }

    @Test
    fun backgroundFetchRequiresInternetAndUnmetered() {
        // 后台预取：有网 + 非计费才放行；移动数据下直接跳过。
        assertTrue(backgroundFetchAllowed(hasInternet = true, notMetered = true))
        assertFalse("metered network must not background-download", backgroundFetchAllowed(true, false))
        assertFalse(backgroundFetchAllowed(false, true))
        assertFalse(backgroundFetchAllowed(false, false))
    }

    @Test
    fun backgroundDeferKeepsReadyOtherwiseLandsOnOffline() {
        // 已有就绪图时不推翻上一张；没有就绪图则落到可重试的离线档，不标 READY、不判永久失败。
        assertEquals(WidgetFetchState.READY, backgroundDeferState(WidgetFetchState.READY))
        assertEquals(WidgetFetchState.OFFLINE, backgroundDeferState(null))
        assertEquals(WidgetFetchState.OFFLINE, backgroundDeferState(WidgetFetchState.OFFLINE))
        assertEquals(WidgetFetchState.OFFLINE, backgroundDeferState(WidgetFetchState.ERROR))
    }

    @Test
    fun activePathBypassesMeteredGateButBackgroundDoesNot() {
        // 有网前提下的四种组合：主动路径在计费网络下也放行；后台路径计费网络暂缓。
        assertEquals(FetchGate.PROCEED, decideFetchGate(userInitiated = true, hasInternet = true, notMetered = true))
        assertEquals("主动触发可走移动数据", FetchGate.PROCEED, decideFetchGate(true, true, false))
        assertEquals(FetchGate.PROCEED, decideFetchGate(false, true, true))
        assertEquals(FetchGate.DEFER_METERED, decideFetchGate(false, true, false))
    }

    @Test
    fun offlineWinsOverMeteredDeferral() {
        // 计费且断网（hasInternet=false, notMetered=false）：必须先判离线，
        // 不能落到 DEFER_METERED 显示“等待 Wi-Fi”；主动/后台两条路径都落 OFFLINE。
        assertEquals(FetchGate.OFFLINE, decideFetchGate(userInitiated = true, hasInternet = false, notMetered = false))
        assertEquals(FetchGate.OFFLINE, decideFetchGate(userInitiated = false, hasInternet = false, notMetered = false))
    }

    @Test
    fun backgroundPathRequiresUnmeteredOnly() {
        assertTrue("后台路径必须非计费", requireUnmeteredFor(userInitiated = false))
        assertFalse("主动路径放行移动数据", requireUnmeteredFor(userInitiated = true))
    }
}
