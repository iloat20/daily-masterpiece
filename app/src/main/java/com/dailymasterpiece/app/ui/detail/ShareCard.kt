package com.dailymasterpiece.app.ui.detail

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.ui.theme.ThemeColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * The card that leaves the app: one wall label and its verse, set the way the
 * detail page sets them — the painting in its black moulding, the tombstone
 * facts underneath, the poem last.
 *
 * Drawn with Canvas rather than composed and captured: the picture has to be
 * two thousand pixels tall and be produced off the UI thread while the user is
 * still looking at the page, and an off-screen Compose tree needs a live window
 * and a layout pass to be drawable at all.
 */
object ShareCard {
    const val WIDTH = 1080
    const val HEIGHT = 1920

    private const val MARGIN = 84f
    private const val FRAME = 14f   // moulding thickness
    private const val MAT = 26f     // passe-partout between moulding and canvas

    private val DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd")

    fun render(
        painting: Painting,
        poem: Poem?,
        palette: ThemeColors,
        artwork: Bitmap?,
        date: LocalDate = LocalDate.now()
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // The room: a faint lift behind the picture so the frame separates from
        // the page, then the same tone all the way down.
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, HEIGHT.toFloat(),
                palette.wall.toArgb(), palette.surface.toArgb(), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bg)

        val contentWidth = WIDTH - MARGIN * 2

        // ---- header ---------------------------------------------------------
        var y = 108f
        text(
            canvas, "每日一画", MARGIN, y,
            paint(palette.accent, 34f, Typeface.SERIF, letterSpacing = 0.18f)
        )
        val datePaint = paint(palette.muted, 26f, Typeface.SANS_SERIF)
        text(canvas, date.format(DATE), WIDTH - MARGIN, y, datePaint, alignRight = true)
        y += 34f
        rule(canvas, MARGIN, y, WIDTH - MARGIN, palette.matte, 1.6f, 0.55f)

        // ---- the work in its frame -----------------------------------------
        val artTop = 186f
        val artBoxW = contentWidth
        val artBoxH = 1010f
        val inner = artBoxW - (FRAME + MAT) * 2
        val innerH = artBoxH - (FRAME + MAT) * 2
        val aspect = if (artwork != null && artwork.height > 0) {
            artwork.width.toFloat() / artwork.height
        } else {
            painting.imageWidth.toFloat() / painting.imageHeight.coerceAtLeast(1)
        }
        var picW = inner
        var picH = picW / aspect
        if (picH > innerH) { picH = innerH; picW = picH * aspect }
        val outerW = picW + (FRAME + MAT) * 2
        val outerH = picH + (FRAME + MAT) * 2
        val outerLeft = (WIDTH - outerW) / 2f
        val frameRect = RectF(outerLeft, artTop, outerLeft + outerW, artTop + outerH)

        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.frame.toArgb() }
        canvas.drawRect(frameRect, framePaint)
        // The bevel: a hairline of light on the top edge, shadow on the bottom,
        // the same trick the in-app mount uses.
        val bevel = Paint().apply {
            shader = LinearGradient(
                0f, frameRect.top, 0f, frameRect.bottom,
                0x33FFFFFF, 0x00000000, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(frameRect, bevel)

        val matRect = RectF(
            frameRect.left + FRAME, frameRect.top + FRAME,
            frameRect.right - FRAME, frameRect.bottom - FRAME
        )
        canvas.drawRect(matRect, Paint().apply { color = palette.matBoard.toArgb() })

        val picRect = RectF(
            matRect.left + MAT, matRect.top + MAT,
            matRect.right - MAT, matRect.bottom - MAT
        )
        if (artwork != null) {
            // Fit inside the mount and centre it, exactly as the page does when
            // the photograph is taller or wider than the box.
            val dst = RectF(picRect)
            val scale = minOf(picRect.width() / artwork.width, picRect.height() / artwork.height)
            val w = artwork.width * scale
            val h = artwork.height * scale
            dst.set(
                picRect.centerX() - w / 2, picRect.centerY() - h / 2,
                picRect.centerX() + w / 2, picRect.centerY() + h / 2
            )
            canvas.drawBitmap(
                artwork,
                Rect(0, 0, artwork.width, artwork.height),
                dst,
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            )
        }
        // Inner edge of the mount, catching the room's light.
        canvas.drawRect(
            picRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x24FFFFFF; style = Paint.Style.STROKE; strokeWidth = 2f }
        )

        // ---- the tombstone --------------------------------------------------
        y = frameRect.bottom + 88f
        val titlePaint = paint(palette.ink, 56f, Typeface.SERIF, bold = true, letterSpacing = 0.02f)
        y += paragraph(canvas, cardTitle(painting.title), MARGIN, y, contentWidth, titlePaint, maxLines = 2, spacing = 1.16f)
        y += 18f
        val artistPaint = paint(palette.ink, 34f, Typeface.SANS_SERIF)
        y += paragraph(canvas, painting.artist, MARGIN, y, contentWidth, artistPaint, maxLines = 1)
        y += 10f
        val metaPaint = paint(palette.muted, 26f, Typeface.SANS_SERIF)
        y += paragraph(canvas, factLine(painting), MARGIN, y, contentWidth, metaPaint, maxLines = 2, spacing = 1.25f)

        // ---- the verse, anchored to the foot of the card ---------------------
        // Hung from the bottom rather than stacked after the label: a portrait
        // format fills the frame's full height, and a verse that simply followed
        // it would leave a hole above the footer on every tall painting.
        val poemPaint = paint(palette.ink, 46f, Typeface.SERIF, letterSpacing = 0.04f)
        val verseLines = if (poem != null && poem.line.isNotBlank()) {
            layout(poem.line, poemPaint, contentWidth.toInt(), 2, 1.34f)
        } else null
        val source = if (poem != null) {
            listOf(poem.dynasty, poem.author).filter { it.isNotBlank() }.joinToString(" · ") +
                if (poem.title.isNotBlank()) "《${poem.title}》" else ""
        } else ""
        val sourceLayout = if (source.isNotBlank()) layout(source, metaPaint, contentWidth.toInt(), 1) else null
        val verseHeight = if (verseLines != null) {
            1.4f + 40f + 30f + verseLines.height + 16f + (sourceLayout?.height ?: 0)
        } else 0f
        val verseTop = if (verseLines != null) HEIGHT - 168f - verseHeight else HEIGHT.toFloat()

        if (verseLines != null) {
            var vy = verseTop
            rule(canvas, MARGIN, vy, WIDTH - MARGIN, palette.matte, 1.4f, 0.4f)
            vy += 40f
            text(
                canvas, "今日诗句", MARGIN, vy,
                paint(palette.muted, 24f, Typeface.SANS_SERIF, letterSpacing = 0.22f)
            )
            vy += 30f
            canvas.save()
            canvas.translate(MARGIN, vy)
            verseLines.draw(canvas)
            canvas.restore()
            vy += verseLines.height + 16f
            sourceLayout?.let {
                canvas.save()
                canvas.translate(MARGIN, vy)
                it.draw(canvas)
                canvas.restore()
            }
        }

        // ---- the reading note, in whatever room is left ----------------------
        // Three lines at most; trimmed to the space between the label and the
        // verse instead of being dropped, so the middle never reads as a gap.
        val bodyTop = y + 40f
        val bodyRoom = (if (verseLines != null) verseTop else HEIGHT - 150f) - 32f - bodyTop
        val lineHeight = 39f
        val bodyLines = (bodyRoom / lineHeight).toInt()
        // Two lines or nothing: a single truncated line of prose reads like a
        // mistake, and the card already carries the facts above the verse.
        if (bodyLines >= 2) {
            val bodyPaint = paint(palette.muted, 26f, Typeface.SANS_SERIF)
            val clean = painting.description.substringBefore("\n")
            val body = layout(clean, bodyPaint, contentWidth.toInt(), minOf(bodyLines, 3), 1.5f)
            canvas.save()
            canvas.translate(MARGIN, bodyTop)
            body.draw(canvas)
            canvas.restore()
        }

        // ---- footer ----------------------------------------------------------
        rule(canvas, MARGIN, HEIGHT - 118f, WIDTH - MARGIN, palette.matte, 1.2f, 0.3f)
        text(
            canvas, "每天一件，慢慢看", MARGIN, HEIGHT - 72f,
            paint(palette.muted, 24f, Typeface.SANS_SERIF, letterSpacing = 0.08f)
        )
        // A small seal, the way the app marks a finished page.
        val seal = RectF(WIDTH - MARGIN - 56f, HEIGHT - 96f, WIDTH - MARGIN, HEIGHT - 40f)
        canvas.drawRect(seal, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.seal.toArgb() })
        text(
            canvas, "画", seal.centerX(), seal.centerY() + 10f,
            paint(palette.onAccent, 26f, Typeface.SERIF, bold = true), alignRight = false, centerX = true
        )
        return bitmap
    }

    /** "1889 · 布面油画 · 大都会艺术博物馆" — museum last, department dropped. */
    private fun factLine(p: Painting): String = listOf(p.year, p.medium, p.museum)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    /**
     * Museum titles run long — a series name is bolted on after "from" ("…, from
     * One Hundred Famous Views of Edo"). The card is a poster, so the series is
     * cut and the sheet keeps the picture's own name.
     */
    private fun cardTitle(raw: String): String {
        val s = raw.replace(Regex("\\s+"), " ").trim()
        if (s.length <= 46) return s
        for (marker in listOf(", from ", ", From ", ", after ", " from ")) {
            val i = s.indexOf(marker)
            if (i in 1 until s.length) return s.substring(0, i)
        }
        val comma = s.indexOf(", ")
        if (comma in 1..70) return s.substring(0, comma)
        return s
    }

    private fun paint(
        color: androidx.compose.ui.graphics.Color,
        size: Float,
        family: Typeface,
        bold: Boolean = false,
        letterSpacing: Float = 0f
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        this.color = color.toArgb()
        textSize = size
        typeface = if (bold) Typeface.create(family, Typeface.BOLD) else family
        this.letterSpacing = letterSpacing
    }

    private fun layout(
        text: String,
        paint: TextPaint,
        width: Int,
        maxLines: Int,
        spacing: Float = 1f
    ): StaticLayout = StaticLayout.Builder
        .obtain(text, 0, text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, spacing)
        .setIncludePad(false)
        .setMaxLines(maxLines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()

    /** Draws a wrapped paragraph at its top-left corner; returns its height. */
    private fun paragraph(
        canvas: Canvas,
        text: String,
        x: Float,
        top: Float,
        width: Float,
        paint: TextPaint,
        maxLines: Int,
        spacing: Float = 1.2f
    ): Float {
        if (text.isBlank()) return 0f
        val l = layout(text, paint, width.toInt(), maxLines, spacing)
        canvas.save()
        canvas.translate(x, top)
        l.draw(canvas)
        canvas.restore()
        return l.height.toFloat()
    }

    /** A single line, optionally flush right or centred, on a baseline. */
    private fun text(
        canvas: Canvas,
        text: String,
        x: Float,
        baseline: Float,
        paint: Paint,
        alignRight: Boolean = false,
        centerX: Boolean = false
    ) {
        val w = paint.measureText(text)
        val left = when {
            centerX -> x - w / 2
            alignRight -> x - w
            else -> x
        }
        canvas.drawText(text, left, baseline, paint)
    }

    private fun rule(canvas: Canvas, x1: Float, y: Float, x2: Float, color: androidx.compose.ui.graphics.Color, width: Float, alpha: Float) {
        val c = color.toArgb()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = (c and 0x00FFFFFF) or (((alpha * 255).toInt() and 0xFF) shl 24)
        }
        canvas.drawRect(x1, y, x2, y + width, paint)
    }
}
