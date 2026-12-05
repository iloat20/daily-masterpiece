package com.dailymasterpiece.app.widget
import android.annotation.SuppressLint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
internal object WidgetType {
    fun fit( text: String, widthPx: Int, density: Float, maxSp: Float, minSp: Float, maxLines: Int, bold: Boolean, maxHeightPx: Int = Int.MAX_VALUE
    ): Float {
        if (text.isBlank() || widthPx <= 0) return maxSp
        val paint = paint(bold)
        var sp = maxSp
        while (sp >= minSp) {
            val layout = layout(text, paint, sp * density, widthPx)
            if (layout.lineCount <= maxLines && endsWell(layout) && layout.height <= maxHeightPx) return sp
            sp -= STEP }
        return minSp }
    fun lines(text: String, widthPx: Int, density: Float, sp: Float, bold: Boolean): Int {
        if (text.isBlank() || widthPx <= 0) return 0
        return layout(text, paint(bold), sp * density, widthPx).lineCount }
    fun lineHeight(density: Float, sp: Float, bold: Boolean): Int = layout("Ag", paint(bold), sp * density, PROBE_WIDTH).height
    private fun paint(bold: Boolean) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL) }
    @SuppressLint("WrongConstant")
    private fun layout(text: String, paint: TextPaint, sizePx: Float, widthPx: Int): StaticLayout {
        paint.textSize = sizePx
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx).setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).setIncludePad(false)
            .build() }
    private fun endsWell(layout: StaticLayout): Boolean {
        if (layout.lineCount <= 1) return true
        val last = layout.lineCount - 1
        return layout.getLineEnd(last) - layout.getLineStart(last) >= 2 }
    private const val STEP = 0.5f
    private const val PROBE_WIDTH = 10_000 }
