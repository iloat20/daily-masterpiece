package com.dailymasterpiece.app.ui.detail
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.ui.theme.ThemeColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
object ShareCard {
    const val WIDTH = 1080
    private const val MARGIN = 84f
    private const val FRAME = 14f
    private const val MAT = 26f
    private const val VERSE_TOP_GAP = 34f
    private const val VERSE_BLOCK_GAP = 44f
    private const val VERSE_BOTTOM_GAP = 150f
    private const val NO_VERSE_BOTTOM_GAP = 120f
    private val DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd")
    fun render( painting: Painting, poem: Poem?, palette: ThemeColors, artwork: Bitmap?, date: LocalDate, regular: Typeface = Typeface.SANS_SERIF, bold: Typeface = Typeface.DEFAULT_BOLD, mark: Bitmap? = null
    ): Bitmap {
        val contentWidth = WIDTH - MARGIN * 2
        val titlePaint = paint(palette.ink, 56f, bold, letterSpacing = 0.02f)
        val artistPaint = paint(palette.ink, 34f, regular)
        val metaPaint = paint(palette.muted, 26f, regular)
        val descriptionPaint = paint(palette.muted, DESCRIPTION_BASE_SIZE, regular)
        val titleLayout = layout( cardTitle(painting.title), titlePaint, contentWidth.toInt(), 2, 1.16f )
        val artistLayout = layout(painting.artist, artistPaint, contentWidth.toInt(), 1)
        val metaLayout = layout( factLine(painting), metaPaint, contentWidth.toInt(), 2, 1.25f )
        val description = painting.description.trim()
        val descriptionPlan: TextLayoutPlan?
        val descriptionLayout: StaticLayout?
        if (description.isBlank()) {
            descriptionPlan = null
            descriptionLayout = null
        } else {
            // 先用基础字号实测一次，把真实行高/行数交给纯函数判断是否需要降级；
            // StaticLayout 只负责最终绘制，不参与「是否压缩、压到多大」的决策。
            val baseLayout = layoutAll(description, descriptionPaint, contentWidth.toInt(), DESCRIPTION_LINE_SPACING)
            val plan = cardTextLayout(
                text = description,
                baseSize = DESCRIPTION_BASE_SIZE,
                maxWidth = contentWidth,
                maxHeight = DESCRIPTION_MAX_HEIGHT,
                naturalHeight = baseLayout.height.toFloat(),
                naturalLineCount = baseLayout.lineCount,
            )
            descriptionPlan = plan
            descriptionLayout = if (plan.fontSize < DESCRIPTION_BASE_SIZE) {
                layoutAll(description, paint(palette.muted, plan.fontSize, regular), contentWidth.toInt(), DESCRIPTION_LINE_SPACING)
            } else {
                baseLayout
            }
        }
        val artTop = 186f
        val artBoxW = contentWidth
        val artBoxH = 1010f
        val inner = artBoxW - (FRAME + MAT) * 2
        val innerH = artBoxH - (FRAME + MAT) * 2
        val aspect = (if (artwork != null && artwork.height > 0) {
            artwork.width.toFloat() / artwork.height
        } else {
            painting.imageWidth.toFloat() / painting.imageHeight.coerceAtLeast(1)
        }).takeIf { it.isFinite() && it > 0f } ?: (4f / 3f)
        var picW = inner
        var picH = picW / aspect
        if (picH > innerH) {
            picH = innerH
            picW = picH * aspect }
        val outerW = picW + (FRAME + MAT) * 2
        val outerH = picH + (FRAME + MAT) * 2
        val outerLeft = (WIDTH - outerW) / 2f
        val frameRect = RectF(outerLeft, artTop, outerLeft + outerW, artTop + outerH)
        val tombstoneTop = frameRect.bottom + 88f
        val artistTop = tombstoneTop + titleLayout.height + 18f
        val metaTop = artistTop + artistLayout.height + 10f
        val bodyTop = metaTop + metaLayout.height + 40f
        val poemPaint = paint(palette.ink, 46f, regular, letterSpacing = 0.04f)
        val verseLines = if (poem != null && poem.line.isNotBlank()) {
            layout(poem.line, poemPaint, contentWidth.toInt(), 2, 1.34f)
        } else null
        val source = if (poem != null) {
            listOf(poem.dynasty, poem.author).filter { it.isNotBlank() }.joinToString(" · ") +
                if (poem.title.isNotBlank()) "《${poem.title}》" else ""
        } else ""
        val sourceLayout = if (source.isNotBlank()) {
            layout(source, metaPaint, contentWidth.toInt(), 1)
        } else null
        val verseHeight = if (verseLines != null) {
            1.4f + VERSE_TOP_GAP + verseLines.height + 16f + (sourceLayout?.height ?: 0)
        } else 0f
        val hasVerse = verseLines != null
        // 描述高度取「实测高度」与「守卫上界」的较小值：超限也不会生成超高画布。
        val bodyHeight = descriptionLayout?.let { layout ->
            minOf(layout.height.toFloat(), descriptionPlan?.heightPx ?: layout.height.toFloat())
        } ?: 0f
        val descriptionNoteHeight = if (descriptionPlan?.overflowed == true) DESCRIPTION_NOTE_HEIGHT else 0f
        // 画布高度跟着内容走：诗句紧接简介，不再把诗句钉在固定 1920 高的底部，
        // 否则短简介与诗句之间会空出一大片。
        val bodyEnd = bodyTop + bodyHeight + descriptionNoteHeight
        val verseTop = if (hasVerse) bodyEnd + VERSE_BLOCK_GAP else 0f
        val contentBottom = if (hasVerse) {
            verseTop + verseHeight + VERSE_BOTTOM_GAP
        } else {
            bodyEnd + NO_VERSE_BOTTOM_GAP
        }
        val posterHeight = ceil(maxOf(contentBottom, frameRect.bottom + 160f)).toInt()
        val height = posterHeight.toFloat()
        val bitmap = createBitmap(WIDTH, posterHeight)
        val canvas = Canvas(bitmap)
        val bg = Paint().apply {
            shader = LinearGradient( 0f, 0f, 0f, height, palette.wall.toArgb(), palette.surface.toArgb(), Shader.TileMode.CLAMP
            ) }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), height, bg)
        var y = 108f
        text( canvas, "米兰", MARGIN, y, paint(palette.accent, 34f, regular, letterSpacing = 0.18f) )
        val datePaint = paint(palette.muted, 26f, regular)
        text(canvas, date.format(DATE), WIDTH - MARGIN, y, datePaint, alignRight = true)
        y += 34f
        rule(canvas, MARGIN, y, WIDTH - MARGIN, palette.matte, 1.6f, 0.55f)
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.frame.toArgb() }
        canvas.drawRect(frameRect, framePaint)
        val bevel = Paint().apply {
            shader = LinearGradient( 0f, frameRect.top, 0f, frameRect.bottom, 0x33FFFFFF, 0x00000000, Shader.TileMode.CLAMP
            ) }
        canvas.drawRect(frameRect, bevel)
        val matRect = RectF( frameRect.left + FRAME, frameRect.top + FRAME, frameRect.right - FRAME, frameRect.bottom - FRAME )
        canvas.drawRect(matRect, Paint().apply { color = palette.matBoard.toArgb() })
        val picRect = RectF( matRect.left + MAT, matRect.top + MAT, matRect.right - MAT, matRect.bottom - MAT )
        if (artwork != null) {
            val dst = RectF(picRect)
            val scale = minOf(picRect.width() / artwork.width, picRect.height() / artwork.height)
            val w = artwork.width * scale
            val h = artwork.height * scale
            dst.set( picRect.centerX() - w / 2, picRect.centerY() - h / 2, picRect.centerX() + w / 2, picRect.centerY() + h / 2 )
            canvas.drawBitmap( artwork, Rect(0, 0, artwork.width, artwork.height), dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            ) }
        canvas.drawRect( picRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x24FFFFFF; style = Paint.Style.STROKE; strokeWidth = 2f } )
        drawLayout(canvas, titleLayout, MARGIN, tombstoneTop)
        drawLayout(canvas, artistLayout, MARGIN, artistTop)
        drawLayout(canvas, metaLayout, MARGIN, metaTop)
        descriptionLayout?.let { layout ->
            // 描述全文仍在 layout 里；超出守卫上界时按条带裁切，不删字、不加省略号。
            canvas.withClip(MARGIN, bodyTop, WIDTH - MARGIN, bodyTop + bodyHeight) {
                withTranslation(MARGIN, bodyTop) { layout.draw(this) } } }
        if (descriptionPlan?.overflowed == true) {
            text( canvas, DESCRIPTION_OVERFLOW_NOTE, MARGIN,
                bodyTop + bodyHeight + DESCRIPTION_NOTE_HEIGHT - 10f,
                paint(palette.muted, DESCRIPTION_NOTE_SIZE, regular) ) }
        if (verseLines != null) {
            var vy = verseTop
            rule(canvas, MARGIN, vy, WIDTH - MARGIN, palette.matte, 1.4f, 0.4f)
            vy += VERSE_TOP_GAP
            canvas.withTranslation(MARGIN, vy) { verseLines.draw(canvas) }
            vy += verseLines.height + 16f
            sourceLayout?.let {
                canvas.withTranslation(MARGIN, vy) { it.draw(canvas) } } }
        // 分享卡右下角不再是旧的红底「画」印，改用和启动图标同一笔墨环，只换成暖白，压在暗底上。
        val markCx = WIDTH - MARGIN - 28f
        val markCy = height - 68f
        if (mark != null) {
            val ring = 42f
            val scale = ring / mark.height.coerceAtLeast(1)
            val w = mark.width * scale
            val h = mark.height * scale
            val dst = RectF(markCx - w / 2f, markCy - h / 2f, markCx + w / 2f, markCy + h / 2f)
            val markPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = PorterDuffColorFilter(palette.ink.toArgb(), PorterDuff.Mode.SRC_IN) }
            canvas.drawBitmap(mark, Rect(0, 0, mark.width, mark.height), dst, markPaint)
        } else {
            val seal = RectF(markCx - 28f, markCy - 28f, markCx + 28f, markCy + 28f)
            canvas.drawRect(seal, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.seal.toArgb() })
            text( canvas, "画", seal.centerX(), seal.centerY() + 10f, paint(palette.onAccent, 26f, bold), alignRight = false, centerX = true ) }
        return bitmap }
    private fun factLine(p: Painting): String = listOf(p.year, p.medium, p.museum)
        .filter { it.isNotBlank() }.joinToString(" · ")
    private fun cardTitle(raw: String): String {
        val s = raw.replace(Regex("\\s+"), " ").trim()
        if (s.length <= 46) return s
        for (marker in listOf(", from ", ", From ", ", after ", " from ")) {
            val i = s.indexOf(marker)
            if (i in 1 until s.length) return s.substring(0, i) }
        val comma = s.indexOf(", ")
        if (comma in 1..70) return s.substring(0, comma)
        return s }
    private fun paint( color: androidx.compose.ui.graphics.Color, size: Float, typeface: Typeface, letterSpacing: Float = 0f
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        this.color = color.toArgb()
        textSize = size
        this.typeface = typeface
        this.letterSpacing = letterSpacing }
    private fun layout( text: String, paint: TextPaint, width: Int, maxLines: Int, spacing: Float = 1f
    ): StaticLayout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, spacing).setIncludePad(false).setMaxLines(maxLines)
        .setEllipsize(TextUtils.TruncateAt.END).build()
    private fun layoutAll( text: String, paint: TextPaint, width: Int, spacing: Float
    ): StaticLayout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, spacing).setIncludePad(false).setMaxLines(Int.MAX_VALUE).build()
    private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, top: Float) {
        canvas.withTranslation(x, top) { layout.draw(canvas) } }
    private fun text( canvas: Canvas, text: String, x: Float, baseline: Float, paint: Paint, alignRight: Boolean = false, centerX: Boolean = false
    ) {
        val w = paint.measureText(text)
        val left = when {
            centerX -> x - w / 2
            alignRight -> x - w
            else -> x }
        canvas.drawText(text, left, baseline, paint) }
    private fun rule( canvas: Canvas, x1: Float, y: Float, x2: Float, color: androidx.compose.ui.graphics.Color, width: Float, alpha: Float
    ) {
        val c = color.toArgb()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = (c and 0x00FFFFFF) or (((alpha * 255).toInt() and 0xFF) shl 24) }
        canvas.drawRect(x1, y, x2, y + width, paint) } }

/** 描述段落守卫的数值上界（纯常量，不依赖 Android 类型）。 */
internal const val DESCRIPTION_BASE_SIZE = 26f
internal const val DESCRIPTION_LINE_SPACING = 1.5f
internal const val DESCRIPTION_MAX_HEIGHT = 720f
internal const val DESCRIPTION_MIN_SCALE = 0.70f
internal const val DESCRIPTION_NOTE_SIZE = 20f
internal const val DESCRIPTION_NOTE_HEIGHT = 30f
internal const val DESCRIPTION_OVERFLOW_NOTE = "简介较长，已压缩"

/** 一次描述排版的守卫结果。[text] 始终是完整原文，plan 不承担截断正文的职责。 */
internal data class TextLayoutPlan(
    val text: String,
    val fontSize: Float,
    val lineCount: Int,
    val heightPx: Float,
    val overflowed: Boolean,
)

/**
 * 描述段落的布局守卫（纯 JVM 函数，不实例化 StaticLayout / Paint）：
 * 1. 先按 [baseSize] 排版；总高度不超 [maxHeight] 时原样返回，字号、行高不变。
 * 2. 超出则按高度比例下调字号；收缩到 [DESCRIPTION_MIN_SCALE] 以上就能放下时，
 *    返回缩小后的字号与等比高度，`overflowed = false`。
 * 3. 到最小字号仍超，则标记 `overflowed = true`，高度钳制在 [maxHeight]；
 *    文本仍为全文，由渲染层按条带裁切并给出提示。
 *
 * [naturalHeight] / [naturalLineCount] 由 Android 层用 StaticLayout 实测后传入；
 * 缺省时走纯 JVM 估算（单元测试路径）。StaticLayout 只负责按算出的字号最终绘制。
 */
internal fun cardTextLayout(
    text: String,
    baseSize: Float,
    maxWidth: Float,
    maxHeight: Float,
    naturalHeight: Float = estimateNaturalHeight(text, baseSize, maxWidth),
    naturalLineCount: Int = estimateLineCount(text, baseSize, maxWidth),
    lineSpacingMultiplier: Float = DESCRIPTION_LINE_SPACING,
    minScale: Float = DESCRIPTION_MIN_SCALE,
): TextLayoutPlan {
    if (text.isBlank()) {
        return TextLayoutPlan(text, baseSize, 0, 0f, overflowed = false)
    }
    val lineHeight = baseSize * lineSpacingMultiplier
    val natural = naturalHeight.coerceAtLeast(lineHeight)
    if (natural <= maxHeight) {
        return TextLayoutPlan(text, baseSize, naturalLineCount, natural, overflowed = false)
    }
    val fitScale = maxHeight / natural
    if (fitScale >= minScale) {
        val fontSize = baseSize * fitScale
        val height = natural * fitScale
        return TextLayoutPlan(text, fontSize, naturalLineCount, height, overflowed = false)
    }
    val minFontSize = baseSize * minScale
    val floorHeight = (natural * minScale).coerceAtMost(maxHeight)
    return TextLayoutPlan(text, minFontSize, naturalLineCount, floorHeight, overflowed = true)
}

internal fun estimateLineCount(text: String, baseSize: Float, maxWidth: Float): Int {
    if (text.isEmpty()) return 0
    val perLine = estimateCharsPerLine(baseSize, maxWidth)
    return text.split('\n').sumOf { para ->
        ceil(para.length.coerceAtLeast(1).toFloat() / perLine).toInt()
    }
}

internal fun estimateNaturalHeight(text: String, baseSize: Float, maxWidth: Float): Float =
    estimateLineCount(text, baseSize, maxWidth) * baseSize * DESCRIPTION_LINE_SPACING

private fun estimateCharsPerLine(baseSize: Float, maxWidth: Float): Int {
    val advance = baseSize * GLYPH_ADVANCE_FACTOR
    return (maxWidth / advance).coerceAtLeast(1f).toInt()
}

private const val GLYPH_ADVANCE_FACTOR = 0.9f
