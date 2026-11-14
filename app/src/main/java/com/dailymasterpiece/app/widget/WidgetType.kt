package com.dailymasterpiece.app.widget

import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/**
 * Picks the caption font sizes by laying the text out for real.
 *
 * Character-count heuristics fail in exactly the case the widget hits: four
 * Chinese glyphs plus two full-width quotes do not fit the ~76dp caption column
 * at 14sp, and the naive table then left the closing quote alone on line two.
 * StaticLayout is the same engine TextView uses, so line counts here match what
 * the launcher will draw.
 */
internal object WidgetType {

    fun fit(
        text: String,
        widthPx: Int,
        density: Float,
        maxSp: Float,
        minSp: Float,
        maxLines: Int,
        bold: Boolean
    ): Float {
        if (text.isBlank() || widthPx <= 0) return maxSp
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        var sp = maxSp
        while (sp >= minSp) {
            val layout = layout(text, paint, sp * density, widthPx)
            if (layout.lineCount <= maxLines && endsWell(layout)) return sp
            sp -= STEP
        }
        return minSp
    }

    private fun layout(text: String, paint: TextPaint, sizePx: Float, widthPx: Int): StaticLayout {
        paint.textSize = sizePx
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setIncludePad(false)
            .build()
    }

    /** A single trailing glyph (usually a closing quote) reads as a bug, not a line. */
    private fun endsWell(layout: StaticLayout): Boolean {
        if (layout.lineCount <= 1) return true
        val last = layout.lineCount - 1
        return layout.getLineEnd(last) - layout.getLineStart(last) >= 2
    }

    private const val STEP = 0.5f
}
