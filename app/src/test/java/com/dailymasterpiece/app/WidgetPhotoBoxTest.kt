package com.dailymasterpiece.app
import com.dailymasterpiece.app.widget.photoBoxWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
/**
 * 小组件里画作不该被砖墙挤成邮票。可裁切的作品照片栏至少占一半宽；
 * 不可裁切（NGL 的 CC BY-NC-ND）的作品只能等比，宽度由画布比例决定。
 */
class WidgetPhotoBoxTest {
    private val frameW = 900
    private val frameH = 360
    @Test
    fun aPortraitPaintingStillGetsHalfThePanel() {
        val width = photoBoxWidth(frameW, frameH, aspect = 0.8f, cropAllowed = true)
        assertTrue("portrait got $width of $frameW", width >= frameW * 52 / 100)
        assertTrue(width <= frameW * 70 / 100)
    }
    @Test
    fun aSquarePaintingFillsMore() {
        // 360 高、1:1 的画布本只值 360 宽，但半个面板起算，于是取到 52% 的下限。
        val width = photoBoxWidth(frameW, frameH, aspect = 1f, cropAllowed = true)
        assertEquals(frameW * 52 / 100, width)
    }
    @Test
    fun aWidePaintingIsCappedButStillLarge() {
        val width = photoBoxWidth(frameW, frameH, aspect = 2.5f, cropAllowed = true)
        assertEquals("no wall may squeeze the caption out", frameW * 70 / 100, width)
    }
    @Test
    fun aNonCroppablePaintingKeepsItsOwnRatio() {
        // 0.62 的画布在 360 高下约 223 宽，低于一半——但 ND 条款优先，绝不裁构图。
        val width = photoBoxWidth(frameW, frameH, aspect = 0.62f, cropAllowed = false)
        assertEquals((frameH * 0.62f).toInt(), width)
        assertTrue(width < frameW / 2)
    }
    @Test
    fun anUnknownAspectUsesTheWidestSensibleBox() {
        assertEquals(frameW * 70 / 100, photoBoxWidth(frameW, frameH, aspect = null, cropAllowed = true))
        assertEquals(frameW * 70 / 100, photoBoxWidth(frameW, frameH, aspect = Float.NaN, cropAllowed = false))
    }
}
