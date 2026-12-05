package com.dailymasterpiece.app

import com.dailymasterpiece.app.widget.WIDGET_RENDER_VERSION
import com.dailymasterpiece.app.widget.keepWidgetCacheFile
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
}
