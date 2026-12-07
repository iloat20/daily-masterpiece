package com.dailymasterpiece.app

import com.dailymasterpiece.app.ui.detail.DESCRIPTION_BASE_SIZE
import com.dailymasterpiece.app.ui.detail.DESCRIPTION_MAX_HEIGHT
import com.dailymasterpiece.app.ui.detail.DESCRIPTION_MIN_SCALE
import com.dailymasterpiece.app.ui.detail.cardTextLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分享卡描述段落布局守卫的回归测试。
 *
 * 上限内：字号等于基础字号、不压缩；超上限：先按比例缩字号，到下限仍超才标记 overflow
 * 并把高度钳制在 [DESCRIPTION_MAX_HEIGHT]。plan 始终携带完整原文，不承担截断正文的职责。
 * 纯 JVM 单测：不构造 StaticLayout / Paint / Canvas。
 */
class ShareCardLayoutTest {

    private val baseSize = DESCRIPTION_BASE_SIZE
    private val maxWidth = 912f
    private val maxHeight = DESCRIPTION_MAX_HEIGHT

    @Test
    fun `short text keeps base size and does not compress`() {
        val plan = cardTextLayout("一幅画的短简介。", baseSize, maxWidth, maxHeight)
        assertFalse(plan.overflowed)
        assertEquals(baseSize, plan.fontSize, 0.001f)
        assertEquals("一幅画的短简介。", plan.text)
    }

    @Test
    fun `medium text still fits without overflow`() {
        val medium = "这是一段中等长度的画作解读，谈到光影、笔触与画意。".repeat(6)
        val plan = cardTextLayout(medium, baseSize, maxWidth, maxHeight)
        assertFalse(plan.overflowed)
        assertEquals(baseSize, plan.fontSize, 0.001f)
        assertTrue(plan.heightPx <= maxHeight)
    }

    @Test
    fun `huge text triggers overflow and clamps height`() {
        val huge = "这幅画描绘了细腻的光影、人物神情与空间层次。".repeat(200)
        val plan = cardTextLayout(huge, baseSize, maxWidth, maxHeight)
        assertTrue(plan.overflowed)
        assertTrue(plan.heightPx <= maxHeight)
        assertEquals(baseSize * DESCRIPTION_MIN_SCALE, plan.fontSize, 0.001f)
    }

    @Test
    fun `plan keeps the full original text without truncation`() {
        val original = "完整保留的简介，不含省略号，也不删去任何一个字。".repeat(10)
        val plan = cardTextLayout(original, baseSize, maxWidth, maxHeight)
        assertEquals(original, plan.text)
        assertEquals(original.length, plan.text.length)
    }

    @Test
    fun `moderate overflow shrinks font but stays non-overflowing`() {
        // 实测自然高度落在 [maxHeight, maxHeight/minScale) 区间：
        // 靠缩字号就能放下，不进入 overflow 降级。
        val naturalHeight = maxHeight * 0.85f / DESCRIPTION_MIN_SCALE
        val plan = cardTextLayout(
            text = "分段验证字号收缩。",
            baseSize = baseSize,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            naturalHeight = naturalHeight,
            naturalLineCount = 30,
        )
        assertFalse(plan.overflowed)
        assertTrue(plan.fontSize < baseSize)
        assertTrue(plan.fontSize >= baseSize * DESCRIPTION_MIN_SCALE)
        assertTrue(plan.heightPx <= maxHeight)
    }

    @Test
    fun `blank text plans zero height`() {
        val plan = cardTextLayout("   ", baseSize, maxWidth, maxHeight)
        assertFalse(plan.overflowed)
        assertEquals(0, plan.lineCount)
        assertEquals(0f, plan.heightPx, 0.001f)
    }
}
