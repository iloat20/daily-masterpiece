package com.dailymasterpiece.app
import androidx.compose.ui.graphics.Color
import com.dailymasterpiece.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
/**
 * 「暗厅」是全应用唯一的主题。这组测试守住两件事：
 * 墙面必须足够暗（画作是唯一亮源），以及所有文字必须读得清（沉浸感不能靠牺牲可读性换）。
 */
class ThemeTest {
    private val c = Gallery

    @Test fun onlyOneThemeExists() {
        // 主题切换已整体移除：Color.kt 的文件级 val 只保留 Gallery 一处配色。
        val declared = Class.forName("com.dailymasterpiece.app.ui.theme.ColorKt").declaredFields.map { it.name }
        assertTrue("Gallery should still be declared, got $declared", "Gallery" in declared)
        listOf("Nocturne", "Archive", "Mineral").forEach {
            assertFalse("$it should be gone from the theme package", it in declared)
        }
    }

    /** 墙面必须近黑但不是纯黑：纯黑会让画框边界消失，OLED 上也会显得刺眼。 */
    @Test fun wallIsNearBlackButNotPure() {
        val luminance = luminance(c.wall)
        assertTrue("wall luminance $luminance should stay under 0.02", luminance < 0.02)
        assertTrue("wall should not be pure black", c.wall.red > 0.02f)
    }

    /** 装裱必须比墙面更暗——画框不能和画争亮度。 */
    @Test fun mountIsDarkerThanWall() {
        assertTrue("frame should be darker than wall", luminance(c.frame) < luminance(c.wall))
        assertTrue("matBoard should be darker than wall", luminance(c.matBoard) < luminance(c.wall))
    }

    /** 墙面与强调色保持低饱和：颜色只做层级，不做装饰。 */
    @Test fun wallAndAccentStayLowSaturation() {
        listOf("wall" to c.wall to 0.12, "accent" to c.accent to 0.28).forEach { (pair, limit) ->
            val (role, color) = pair
            val chroma = max(color.red, max(color.green, color.blue)) - min(color.red, min(color.green, color.blue))
            assertTrue("$role chroma $chroma should stay under $limit", chroma < limit)
        }
    }

    /** matte 是发丝线色，永远不能指向 accent。 */
    @Test fun matteIsNeutralAndNotAccent() {
        assertNotEquals("matte must not equal accent", c.accent, c.matte)
        val chroma = max(c.matte.red, max(c.matte.green, c.matte.blue)) - min(c.matte.red, min(c.matte.green, c.matte.blue))
        assertTrue("matte chroma $chroma should stay under 0.12", chroma < 0.12f)
    }

    /** 正文与次级文字在墙面 / 展签底上都要达到 WCAG AA（4.5:1）。 */
    @Test fun bodyTextMeetsContrast() {
        listOf("wall" to c.wall, "plate" to c.plate, "surface" to c.surface).forEach { (bgName, bg) ->
            assertTrue("ink on $bgName = ${contrast(c.ink, bg)}", contrast(c.ink, bg) >= 4.5)
            assertTrue("muted on $bgName = ${contrast(c.muted, bg)}", contrast(c.muted, bg) >= 4.5)
            assertTrue("accent on $bgName = ${contrast(c.accent, bg)}", contrast(c.accent, bg) >= 4.5)
            assertTrue("sealInk on $bgName = ${contrast(c.sealInk, bg)}", contrast(c.sealInk, bg) >= 4.5)
        }
    }

    /** 印章底要压得住白字，onAccent 要在 accent 上读得清。 */
    @Test fun backdropsCarryTheirText() {
        assertTrue("white on seal = ${contrast(Color.White, c.seal)}", contrast(Color.White, c.seal) >= 4.5)
        assertTrue("onAccent on accent = ${contrast(c.onAccent, c.accent)}", contrast(c.onAccent, c.accent) >= 4.5)
    }

    /** 展签底必须与墙面有可见差，否则面板会和墙融成一片。 */
    @Test fun plateStaysDistinctFromWall() {
        assertTrue("plate should differ from wall", contrast(c.plate, c.wall) > 1.01)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(c: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }
}
