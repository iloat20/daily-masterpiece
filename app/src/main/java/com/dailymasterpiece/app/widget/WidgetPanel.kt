package com.dailymasterpiece.app.widget
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import kotlin.math.max
import kotlin.math.min

/**
 * 小组件整块面板：一张 [Frame] 尺寸的位图，照片、砖墙、标题、落款、日期都画在里面。
 *
 * 为什么不用 Glance 的 Row/Column 排：真实占位由 launcher 决定，和读到的
 * appWidgetOptions 常常不一致；Row 里靠 `fillMaxHeight` 撑高的子项会退化成
 * "高度等于自己的图片"，于是照片只占半块砖、字被挤成两行。合成一张位图之后，
 * 所有比例都在这一张里定死，外面只剩一个 fillMaxSize 的 Image。
 */
internal object WidgetPanel {
    fun compose(
        frame: Frame,
        photo: Bitmap?,
        aspect: Float?,
        cropAllowed: Boolean,
        title: String,
        credit: String,
        museum: String,
        date: String,
        weekday: String,
        status: String,
    ): Bitmap {
        val width = frame.width
        val height = frame.height
        val density = frame.density
        val textDensity = frame.textDensity
        val out = createBitmap(width, height)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(11, 11, 13))
        val photoWidth = photoBoxWidth(width, height, aspect, cropAllowed)
        drawPhoto(canvas, photo, photoWidth, height, cover = cropAllowed)
        val wallWidth = max(1, width - photoWidth)
        val wall = WidgetArt.wall(wallWidth, height, density)
        canvas.drawBitmap(wall, photoWidth.toFloat(), 0f, null)
        val captionLeft = photoWidth + (CAPTION_START_DP * density)
        val captionWidth = (wallWidth - (CAPTION_PADDING_DP * density)).toInt().coerceAtLeast(1)
        drawCaption(canvas, captionLeft, captionWidth, height, frame, title, credit, museum, date, weekday)
        if (status.isNotBlank()) drawStatus(canvas, photoWidth, height, status, textDensity, density)
        return out
    }

    private fun drawPhoto(canvas: Canvas, photo: Bitmap?, width: Int, height: Int, cover: Boolean) {
        if (photo == null || photo.isRecycled) return
        val scale = if (cover) {
            max(width / photo.width.toFloat(), height / photo.height.toFloat())
        } else {
            min(width / photo.width.toFloat(), height / photo.height.toFloat())
        }
        val drawnW = photo.width * scale
        val drawnH = photo.height * scale
        val left = (width - drawnW) / 2f
        val top = (height - drawnH) / 2f
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawBitmap(photo, null, RectF(left, top, left + drawnW, top + drawnH), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
        // 照片与砖墙之间那道窄阴影：让画面像是嵌进墙里，而不是贴上去的。
        val seamWidth = width * 0.14f
        val seam = Paint(Paint.DITHER_FLAG).apply {
            shader = LinearGradient(width - seamWidth, 0f, width.toFloat(), 0f, intArrayOf(0x00000000, 0x40000000), null, Shader.TileMode.CLAMP) }
        canvas.drawRect(width - seamWidth, 0f, width.toFloat(), height.toFloat(), seam)
    }

    private fun drawCaption(
        canvas: Canvas,
        left: Float,
        captionWidth: Int,
        frameHeight: Int,
        frame: Frame,
        title: String,
        credit: String,
        museum: String,
        date: String,
        weekday: String,
    ) {
        val density = frame.density
        val textDensity = frame.textDensity
        val measureWidth = (captionWidth * MEASURE_SLACK).toInt().coerceAtLeast(1)
        val creditSp = WidgetType.fit(credit, measureWidth, textDensity, CREDIT_MAX_SP, CREDIT_MIN_SP, 1, bold = false)
        val museumSp = WidgetType.fit(museum, measureWidth, textDensity, MUSEUM_MAX_SP, MUSEUM_MIN_SP, 2, bold = false)
        fun rowPx(sp: Float, bold: Boolean = false) = WidgetType.lineHeight(textDensity, sp, bold).toFloat()
        val footerPx = rowPx(FOOTER_SP, bold = true)
        val reservedPx = (CAPTION_TOP_DP + CAPTION_BOTTOM_DP + TITLE_GAP_DP + CREDIT_GAP_DP + FOOTER_GAP_DP) * density +
            rowPx(creditSp) + 2 * rowPx(museumSp) + footerPx
        val titleBudgetPx = (frameHeight - reservedPx).coerceAtLeast(0f)
        val titleLines = (titleBudgetPx / rowPx(TITLE_MIN_SP, bold = true)).toInt().coerceIn(2, 4)
        val titleSp = WidgetType.fit(title, measureWidth, textDensity, maxSp = TITLE_MAX_SP, minSp = TITLE_MIN_SP, maxLines = titleLines, bold = true, maxHeightPx = titleBudgetPx.toInt())
        val creditDrawSp = minOf(creditSp, titleSp)
        var y = CAPTION_TOP_DP * density
        if (title.isNotBlank()) {
            val layout = block(title, textDensity, titleSp, captionWidth, titleLines, Color.WHITE, bold = true, ellipsize = true)
            canvas.save()
            canvas.clipRect(left, y, left + captionWidth, y + layout.height.toFloat())
            canvas.translate(left, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height.toFloat()
        }
        y += TITLE_GAP_DP * density
        if (credit.isNotBlank()) {
            val paint = linePaint(textDensity, creditDrawSp, Color.rgb(0xDD, 0xD7, 0xC9), bold = false)
            canvas.drawText(credit, left, y - paint.fontMetrics.ascent, paint)
            y += rowPx(creditDrawSp)
        }
        y += CREDIT_GAP_DP * density
        if (museum.isNotBlank()) {
            val layout = block(museum, textDensity, museumSp, captionWidth, 2, Color.rgb(0xB8, 0xB2, 0xA6), bold = false, ellipsize = true)
            canvas.save()
            canvas.clipRect(left, y, left + captionWidth, y + layout.height.toFloat())
            canvas.translate(left, y)
            layout.draw(canvas)
            canvas.restore()
        }
        // 日期与星期贴住面板底边，和标题区之间由空白撑开。
        val footerTop = frameHeight - (CAPTION_BOTTOM_DP * density) - footerPx
        val footer = linePaint(textDensity, FOOTER_SP, Color.WHITE, bold = true)
        canvas.drawText(date, left, footerTop - footer.fontMetrics.ascent, footer)
        if (weekday.isNotBlank()) {
            canvas.drawText(weekday, left + captionWidth - footer.measureText(weekday), footerTop - footer.fontMetrics.ascent, footer)
        }
    }

    private fun drawStatus(canvas: Canvas, photoWidth: Int, height: Int, status: String, textDensity: Float, density: Float) {
        val paint = linePaint(textDensity, PHOTO_STATUS_SP, 0xB3C9A35C.toInt(), bold = false)
        val pad = PHOTO_STATUS_PADDING_DP * density
        val x = pad
        val baseline = height - pad - paint.fontMetrics.descent
        canvas.save()
        canvas.clipRect(0f, 0f, photoWidth.toFloat(), height.toFloat())
        canvas.drawText(status, x, baseline, paint)
        canvas.restore()
    }

    private fun linePaint(textDensity: Float, sp: Float, color: Int, bold: Boolean) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = sp * textDensity
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    @android.annotation.SuppressLint("WrongConstant")
    private fun block(text: String, textDensity: Float, sp: Float, width: Int, maxLines: Int, color: Int, bold: Boolean, ellipsize: Boolean): StaticLayout {
        val paint = linePaint(textDensity, sp, color, bold)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .apply { if (ellipsize) setEllipsize(android.text.TextUtils.TruncateAt.END) }
            .build()
    }
}

/** 一块小组件的像素尺寸与两种密度：文字按用户的字体缩放单独算一遍。 */
internal data class Frame(val width: Int, val height: Int, val density: Float, val textDensity: Float)

internal const val PHOTO_WEIGHT_NUM = 7
internal const val PHOTO_WEIGHT_DEN = 10
internal const val PHOTO_MIN_WEIGHT_NUM = 52
internal const val PHOTO_MIN_WEIGHT_DEN = 100
internal const val PHOTO_STATUS_SP = 8.5f
internal const val PHOTO_STATUS_PADDING_DP = 14f
internal const val MEASURE_SLACK = 0.97f
internal const val CAPTION_START_DP = 12f
internal const val CAPTION_END_DP = 10f
internal const val CAPTION_PADDING_DP = CAPTION_START_DP + CAPTION_END_DP
internal const val CAPTION_TOP_DP = 10f
internal const val CAPTION_BOTTOM_DP = 8f
internal const val TITLE_GAP_DP = 4f
internal const val CREDIT_GAP_DP = 3f
internal const val FOOTER_GAP_DP = 4f
internal const val TITLE_MAX_SP = 14f
internal const val TITLE_MIN_SP = 9f
internal const val CREDIT_MAX_SP = 9.5f
internal const val CREDIT_MIN_SP = 7.5f
internal const val MUSEUM_MAX_SP = 9f
internal const val MUSEUM_MIN_SP = 7f
internal const val FOOTER_SP = 11f
