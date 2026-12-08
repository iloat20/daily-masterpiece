package com.dailymasterpiece.app

import com.dailymasterpiece.app.widget.photoBoxWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 照片栏宽度的属性测试：随机 4000 个面板与画布比例，核对三条承诺——
 * 可裁切的作品占 52%–70%，不可裁切的严格等比，任何情况都不越过面板。
 */
class WidgetPhotoBoxPropertyTest {
    private val random = Random(20261208)

    @Test
    fun croppableWorksStayBetweenHalfAndSeventyPercent() {
        repeat(4000) {
            val frameW = random.nextInt(180, 2400)
            val frameH = random.nextInt(90, 1200)
            val aspect = random.nextFloat() * 4.5f + 0.1f
            val width = photoBoxWidth(frameW, frameH, aspect, cropAllowed = true)
            val max = maxOf(1, frameW * 70 / 100)
            val min = minOf(max, maxOf(1, frameW * 52 / 100))
            assertTrue("frame ${frameW}x$frameH aspect $aspect gave $width", width in min..max)
        }
    }

    @Test
    fun nonCroppableWorksKeepTheirRatio() {
        repeat(4000) {
            val frameW = random.nextInt(180, 2400)
            val frameH = random.nextInt(90, 1200)
            val aspect = random.nextFloat() * 4.5f + 0.1f
            val width = photoBoxWidth(frameW, frameH, aspect, cropAllowed = false)
            val max = maxOf(1, frameW * 70 / 100)
            val wanted = (frameH * aspect).roundToInt().coerceIn(1, max)
            assertEquals("frame ${frameW}x$frameH aspect $aspect", wanted, width)
            if (wanted < max) {
                val drawn = width.toFloat() / frameH
                assertTrue("ratio drifted: $drawn vs $aspect", abs(drawn - aspect) <= 0.02f)
            }
        }
    }

    @Test
    fun anUnknownCanvasFallsBackToTheWidestBox() {
        repeat(400) {
            val frameW = random.nextInt(180, 2400)
            val frameH = random.nextInt(90, 1200)
            val max = maxOf(1, frameW * 70 / 100)
            assertEquals(max, photoBoxWidth(frameW, frameH, null, cropAllowed = true))
            assertEquals(max, photoBoxWidth(frameW, frameH, 0f, cropAllowed = false))
        }
    }

    @Test
    fun noBoxEverExceedsThePanel() {
        repeat(4000) {
            val frameW = random.nextInt(1, 2400)
            val frameH = random.nextInt(1, 1200)
            val aspect = random.nextFloat() * 8f
            listOf(true, false).forEach { crop ->
                val width = photoBoxWidth(frameW, frameH, aspect, crop)
                assertTrue("width $width over panel $frameW", width in 1..maxOf(1, frameW * 70 / 100))
            }
        }
    }
}
