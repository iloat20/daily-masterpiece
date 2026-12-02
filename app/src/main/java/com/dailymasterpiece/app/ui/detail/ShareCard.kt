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
import kotlin.math.ceil

/**
 * The card that leaves the app: one wall label, the complete reading note, and
 * its verse, set the way the detail page sets them — the painting in its black
 * moulding, the tombstone facts underneath, the full description, the poem last.
 *
 * Drawn with Canvas rather than composed and captured: the picture has to be
 * at least two thousand pixels tall and be produced off the UI thread while the
 * user is still looking at the page, and an off-screen Compose tree needs a live
 * window and a layout pass to be drawable at all.
 *
 * The poster grows taller when a description needs more than the base 1920px.
 * A fixed-height card previously clipped the note to three lines (and often to
 * zero when a long title left no room before the anchored verse); the full note
 * is now part of the share, never an ellipsized teaser.
 */
object ShareCard {
    const val WIDTH = 1080

    /** Minimum poster height; long descriptions add height below the facts. */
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
        date: LocalDate = LocalDate.now(),
        regular: Typeface = Typeface.SANS_SERIF,
        bold: Typeface = Typeface.DEFAULT_BOLD
    ): Bitmap {
        val contentWidth = WIDTH - MARGIN * 2

        // Measure everything before allocating the bitmap: the description is
        // unbounded and decides how tall this poster has to be.
        val titlePaint = paint(palette.ink, 56f, bold, letterSpacing = 0.02f)
        val artistPaint = paint(palette.ink, 34f, regular)
        val metaPaint = paint(palette.muted, 26f, regular)
        val descriptionPaint = paint(palette.muted, 26f, regular)

        val titleLayout = layout(
            cardTitle(painting.title), titlePaint, contentWidth.toInt(), 2, 1.16f
        )
        val artistLayout = layout(painting.artist, artistPaint, contentWidth.toInt(), 1)
        val metaLayout = layout(
            factLine(painting), metaPaint, contentWidth.toInt(), 2, 1.25f
        )
        val description = painting.description.trim()
        val descriptionLayout = if (description.isBlank()) {
            null
        } else {
            layoutAll(description, descriptionPaint, contentWidth.toInt(), 1.5f)
        }

        // The work in its frame. This stays at the top of every poster; the
        // note below it is what makes the sheet grow.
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
        if (picH > innerH) {
            picH = innerH
            picW = picH * aspect
        }
        val outerW = picW + (FRAME + MAT) * 2
        val outerH = picH + (FRAME + MAT) * 2
        val outerLeft = (WIDTH - outerW) / 2f
        val frameRect = RectF(outerLeft, artTop, outerLeft + outerW, artTop + outerH)

        val tombstoneTop = frameRect.bottom + 88f
        val artistTop = tombstoneTop + titleLayout.height + 18f
        val metaTop = artistTop + artistLayout.height + 10f
        val bodyTop = metaTop + metaLayout.height + 40f

        // The verse is hung from the foot of the card. The poster height is the
        // body top + the complete note + a breathing gap + the verse/footer
        // area; 1920 remains the floor for short notes.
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
            1.4f + 40f + 30f + verseLines.height + 16f + (sourceLayout?.height ?: 0)
        } else 0f
        val hasVerse = verseLines != null
        val bodyHeight = (descriptionLayout?.height ?: 0).toFloat()
        val tailHeight = if (hasVerse) 168f + verseHeight else 150f
        val posterHeight = maxOf(
            HEIGHT.toFloat(),
            bodyTop + bodyHeight + 32f + tailHeight
        ).let { ceil(it).toInt() }
        val height = posterHeight.toFloat()

        val bitmap = Bitmap.createBitmap(WIDTH, posterHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // The room: a faint lift behind the picture so the frame separates from
        // the page, then the same tone all the way down.
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, height,
                palette.wall.toArgb(), palette.surface.toArgb(), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), height, bg)

        // ---- header ---------------------------------------------------------
        var y = 108f
        text(
            canvas, "每日一画", MARGIN, y,
            paint(palette.accent, 34f, regular, letterSpacing = 0.18f)
        )
        val datePaint = paint(palette.muted, 26f, regular)
        text(canvas, date.format(DATE), WIDTH - MARGIN, y, datePaint, alignRight = true)
        y += 34f
        rule(canvas, MARGIN, y, WIDTH - MARGIN, palette.matte, 1.6f, 0.55f)

        // ---- the work in its frame -----------------------------------------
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
        drawLayout(canvas, titleLayout, MARGIN, tombstoneTop)
        drawLayout(canvas, artistLayout, MARGIN, artistTop)
        drawLayout(canvas, metaLayout, MARGIN, metaTop)

        // ---- the complete reading note --------------------------------------
        // No max-line cap and no substring-before-newline: every paragraph of
        // painting.description is drawn. The poster already grew to hold it.
        descriptionLayout?.let {
            canvas.save()
            canvas.translate(MARGIN, bodyTop)
            it.draw(canvas)
            canvas.restore()
        }

        // ---- the verse, anchored to the foot of the card ---------------------
        if (verseLines != null) {
            val verseTop = height - 168f - verseHeight
            var vy = verseTop
            rule(canvas, MARGIN, vy, WIDTH - MARGIN, palette.matte, 1.4f, 0.4f)
            vy += 40f
            text(
                canvas, "今日诗句", MARGIN, vy,
                paint(palette.muted, 24f, regular, letterSpacing = 0.22f)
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

        // ---- footer ----------------------------------------------------------
        rule(canvas, MARGIN, height - 118f, WIDTH - MARGIN, palette.matte, 1.2f, 0.3f)
        text(
            canvas, "每天一件，慢慢看", MARGIN, height - 72f,
            paint(palette.muted, 24f, regular, letterSpacing = 0.08f)
        )
        // A small seal, the way the app marks a finished page.
        val seal = RectF(WIDTH - MARGIN - 56f, height - 96f, WIDTH - MARGIN, height - 40f)
        canvas.drawRect(seal, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.seal.toArgb() })
        text(
            canvas, "画", seal.centerX(), seal.centerY() + 10f,
            paint(palette.onAccent, 26f, bold), alignRight = false, centerX = true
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
        typeface: Typeface,
        letterSpacing: Float = 0f
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        this.color = color.toArgb()
        textSize = size
        this.typeface = typeface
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

    /**
     * The reading note is deliberately unbounded. It is not a teaser: the share
     * card must carry every paragraph that the detail screen shows.
     */
    private fun layoutAll(
        text: String,
        paint: TextPaint,
        width: Int,
        spacing: Float
    ): StaticLayout = StaticLayout.Builder
        .obtain(text, 0, text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, spacing)
        .setIncludePad(false)
        .setMaxLines(Int.MAX_VALUE)
        .build()

    private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, top: Float) {
        canvas.save()
        canvas.translate(x, top)
        layout.draw(canvas)
        canvas.restore()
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

    private fun rule(
        canvas: Canvas,
        x1: Float,
        y: Float,
        x2: Float,
        color: androidx.compose.ui.graphics.Color,
        width: Float,
        alpha: Float
    ) {
        val c = color.toArgb()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = (c and 0x00FFFFFF) or (((alpha * 255).toInt() and 0xFF) shl 24)
        }
        canvas.drawRect(x1, y, x2, y + width, paint)
    }
}

