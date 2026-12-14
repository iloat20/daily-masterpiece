package com.dailymasterpiece.app

import com.dailymasterpiece.app.widget.FetchGate
import com.dailymasterpiece.app.widget.WIDGET_RENDER_VERSION
import com.dailymasterpiece.app.widget.WidgetFetchState
import com.dailymasterpiece.app.widget.artKey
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
    private val token = artKey(7, "https://example.org/old.jpg")

    @Test
    fun keepsTheCurrentArtworkSourceButNotAnotherArtwork() {
        assertTrue(keepWidgetCacheFile("src_${token}_v$v.img", 0L, token))
        assertTrue(keepWidgetCacheFile("next_9_v$v.img", 0L, token))

        val other = artKey(6, "https://example.org/other.jpg")
        assertFalse(keepWidgetCacheFile("src_${other}_v$v.img", 0L, token))
    }

    @Test
    fun oldPerSizeCropsArePrunedOnceThePanelIsOneBitmap() {
        // 面板改成整块位图后不再写裁图；沿用下来的 *.<w>x<h>_v*.jpg 只会白占盘。
        assertFalse(keepWidgetCacheFile("${token}_500x300_v$v.jpg", 0L, token))
        assertFalse(keepWidgetCacheFile("${token}_500x300_fit_$v.jpg", 0L, token))
    }

    @Test
    fun theSameSlotWithANewPaintingGetsANewCacheToken() {
        // 槽位号不变、换画：缓存键必须变，否则小组件会一直复用上一张的旧照片。
        val slot = 2026337
        val before = artKey(slot, "https://api.nga.gov/iiif/lococo-vase/full/!800,800/0/default.jpg")
        val after = artKey(slot, "https://api.nga.gov/iiif/pissarro-louvre-rainy/full/!800,800/0/default.jpg")
        assertFalse("换画必须换缓存键", before == after)
        assertEquals(before, artKey(slot, "https://api.nga.gov/iiif/lococo-vase/full/!800,800/0/default.jpg"))
        assertTrue(keepWidgetCacheFile("src_${after}_v$v.img", 0L, after))
        assertFalse("old painting's source must be pruned", keepWidgetCacheFile("src_${before}_v$v.img", 0L, after))
    }

    @Test
    fun stalePartialFilesArePrunedEvenWhenTheyShareTheSourcePrefix() {
        val fresh = 9L * 60 * 1000
        val stale = 11L * 60 * 1000

        assertTrue(keepWidgetCacheFile("src_${token}_v$v.img.part", fresh, token))
        assertTrue(keepWidgetCacheFile("src_${token}_v$v.img.part-app", fresh, token))
        assertFalse("a killed process must not leave this forever", keepWidgetCacheFile("src_${token}_v$v.img.part", stale, token))
        assertFalse(keepWidgetCacheFile("src_${token}_v$v.img.part-app", stale, token))

        assertTrue(keepWidgetCacheFile("next_9_v$v.img.part", fresh, token))
        assertFalse(keepWidgetCacheFile("next_9_v$v.img.part", stale, token))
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
