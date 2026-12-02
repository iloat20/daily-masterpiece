package com.dailymasterpiece.app.widget

import android.annotation.SuppressLint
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
 *
 * Measuring with the *sans* face matters: the label is rendered in sans-serif,
 * and a different measurement under-reports the width, which is how a title
 * that "fit" on paper still arrived on the launcher with an ellipsis.
 */
internal object WidgetType {

    fun fit(
        text: String,
        widthPx: Int,
        density: Float,
        maxSp: Float,
        minSp: Float,
        maxLines: Int,
        bold: Boolean,
        maxHeightPx: Int = Int.MAX_VALUE
    ): Float {
        if (text.isBlank() || widthPx <= 0) return maxSp
        val paint = paint(bold)
        var sp = maxSp
        while (sp >= minSp) {
            val layout = layout(text, paint, sp * density, widthPx)
            // Height is checked on the layout itself rather than on a line-count
            // estimate: the label has to leave the date footer its room, and
            // "lines x 1.2" is exactly the guess that gets that wrong.
            if (layout.lineCount <= maxLines && endsWell(layout) && layout.height <= maxHeightPx) return sp
            sp -= STEP
        }
        return minSp
    }

    /**
     * Rows [text] occupies at [sp]. Lets the caller price the fixed rows of the
     * label before deciding how many lines the title can afford.
     */
    fun lines(text: String, widthPx: Int, density: Float, sp: Float, bold: Boolean): Int {
        if (text.isBlank() || widthPx <= 0) return 0
        return layout(text, paint(bold), sp * density, widthPx).lineCount
    }

    /**
     * Height of one row at [sp], straight from the text engine.
     *
     * Guessing "1.25 x the point size" was wrong in both directions: it made the
     * label reserve more height than it used, so the title was denied a line it
     * could actually have paid for.
     */
    fun lineHeight(density: Float, sp: Float, bold: Boolean): Int =
        layout("Ag", paint(bold), sp * density, PROBE_WIDTH).height

    private fun paint(bold: Boolean) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        // The same family the Text composable asks for, so the measurement is
        // the one the launcher will actually lay out.
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    // `Layout.BREAK_STRATEGY_HIGH_QUALITY` and `LineBreaker.BREAK_STRATEGY_HIGH_QUALITY`
    // are the same int (1); newer lint runs spell the constant with the
    // LineBreaker class, but that class is API 29 and StaticLayout.Builder is
    // API 23. Suppress the spelling check rather than raise the API floor.
    @SuppressLint("WrongConstant")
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

    /** Wide enough that the probe string never wraps. */
    private const val PROBE_WIDTH = 10_000
}
