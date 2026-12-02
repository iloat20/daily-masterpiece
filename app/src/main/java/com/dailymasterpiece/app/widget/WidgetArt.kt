package com.dailymasterpiece.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Paints the two opaque halves of the widget.
 *
 * RemoteViews cannot express gradients, a photo scrim or a wall texture, so
 * those live here as bitmaps. Text is deliberately *not* painted: it stays a
 * TextView so it remains crisp under the launcher's resize and font scaling.
 */
internal object WidgetArt {

    // The brick wall depends only on size, never on the date. Re-baking it on
    // every provideGlance (including each resize) was the largest recurring
    // bitmap allocation in the widget path.
    private const val WALL_CACHE_LIMIT = 4
    private val wallCache = object : LinkedHashMap<String, Bitmap>(WALL_CACHE_LIMIT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
            size > WALL_CACHE_LIMIT
    }

    /**
     * Photo panel: the whole painting, scaled to fill the panel edge to edge.
     *
     * The widget used to centre-crop this like the Today page's frame, which
     * cut the sides off a landscape painting and made the home screen and the
     * detail page disagree about what the work looked like. Version 10 then
     * switched to aspect-fit, which kept the composition but left gallery
     * black bars on either side. The panel width is now derived from the
     * canvas ratio, so an uncropped painting exactly fills its column; the
     * `max` cover below is only the safety net for a panoramic source wider
     * than the 70% column cap.
     */
    fun photo(source: Bitmap, width: Int, height: Int): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFF0B0B0D.toInt())
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

        // Cover the panel, never distort. When the caller sized the column
        // from the source ratio this is an exact fit; otherwise it centre-
        // crops the overflow instead of leaving bars.
        val scale = max(width / source.width.toFloat(), height / source.height.toFloat())
        val drawnW = source.width * scale
        val drawnH = source.height * scale
        val left = (width - drawnW) / 2f
        val top = (height - drawnH) / 2f
        canvas.drawBitmap(source, null, RectF(left, top, left + drawnW, top + drawnH), paint)

        // No bottom scrim: the date/weekday line lives on the wall label now,
        // so darkening the lower half of every painting has no purpose.

        // Soft shadow along the seam so the photo reads as a separate panel.
        val seamWidth = width * 0.14f
        val seam = Paint(Paint.DITHER_FLAG).apply {
            shader = LinearGradient(
                width - seamWidth, 0f, width.toFloat(), 0f,
                intArrayOf(0x00000000, 0x40000000),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(width - seamWidth, 0f, width.toFloat(), height.toFloat(), seam)
        return out
    }

    /**
     * Caption panel: a black brick wall. Bricks are laid in a running bond with a
     * deterministic jitter so the wall never looks like wallpaper, then lit from
     * the top-right like the reference.
     *
     * The palette is charcoal, not brown (2026-11-26): red, green and blue are
     * one and two levels apart so a warm display profile cannot drift the wall
     * toward olive, and the highlight is neutral white rather than the old cream
     * radial, which was what actually made the bricks look wooden.
     */
    fun wall(width: Int, height: Int, density: Float): Bitmap {
        val key = "${width}x${height}@$density"
        synchronized(wallCache) {
            wallCache[key]?.let { if (!it.isRecycled) return it }
        }
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        val canvas = Canvas(out)
        canvas.drawColor(MORTAR)

        val brickH = 10f * density
        val brickW = 22f * density
        // Thin mortar: a 2.4dp joint read as tile grout, not brickwork.
        val gap = max(0.8f, 0.8f * density)
        val random = Random(20261114)
        val brick = Paint()

        var y = -brickH * 0.45f
        var row = 0
        while (y < height) {
            var x = if (row % 2 == 0) -brickW * 0.25f else -brickW * 0.75f
            while (x < width) {
                val tone = 0x11 + random.nextInt(0x09)
                // A brick is lit from above: the vertical ramp is what
                // separates it from flat vector rectangles. The green/blue
                // bias is deliberate — it is the difference between black
                // brick and a blackout panel.
                brick.shader = LinearGradient(
                    x, y, x, y + brickH,
                    Color.rgb(tone + 8, tone + 9, tone + 11),
                    Color.rgb(max(tone - 5, 0), max(tone - 4, 0), max(tone - 3, 0)),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(
                    max(x + gap, 0f),
                    max(y + gap, 0f),
                    min(x + brickW - gap, width.toFloat()),
                    min(y + brickH - gap, height.toFloat()),
                    brick
                )
                x += brickW
            }
            y += brickH
            row++
        }
        brick.shader = null

        // Grain: at 4x2 the wall is only ~100dp wide, and a perfectly smooth
        // wall reads as a coloured block rather than masonry.
        val grain = Paint()
        repeat(width * height / 900) {
            grain.color = if (random.nextBoolean()) 0x12FFFFFF else 0x18000000
            val gx = random.nextFloat() * width
            val gy = random.nextFloat() * height
            // drawPoint with a butt cap can render nothing; a 1px rect cannot.
            canvas.drawRect(gx, gy, gx + 1f, gy + 1f, grain)
        }

        val light = Paint(Paint.DITHER_FLAG).apply {
            shader = RadialGradient(
                width * 0.8f, -height * 0.3f, width * 1.45f,
                intArrayOf(0x14FFFFFF, 0x06FFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), light)

        val shade = Paint(Paint.DITHER_FLAG).apply {
            shader = LinearGradient(
                0f, height.toFloat(), 0f, height * 0.35f,
                intArrayOf(0x66000000, 0x00000000),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, height * 0.35f, width.toFloat(), height.toFloat(), shade)
        synchronized(wallCache) { wallCache[key] = out }
        return out
    }

    /**
     * Drop the baked wall cache under memory pressure. The bitmaps are not
     * recycled: a launcher may still be drawing the one it was handed through
     * `ImageProvider`, and letting GC reclaim it is safe where recycling is not.
     */
    fun trimMemory() {
        synchronized(wallCache) { wallCache.clear() }
    }

    /** Offline / image blocked: a quiet gallery wall instead of a broken image. */
    fun placeholder(width: Int, height: Int, density: Float): Bitmap {        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val back = Paint().apply {
            // Same black as the brick wall beside it: a brown placeholder next to
            // a black wall read as a broken panel rather than a waiting one.
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(0xFF1C1C1E.toInt(), 0xFF0B0B0D.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), back)
        val inset = 12f * density
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1f, density)
            color = 0x33C9A35C
        }
        canvas.drawRect(inset, inset, width - inset, height - inset, frame)
        return out
    }

    /** Mortar between the black bricks: a shade under the darkest brick. */
    private const val MORTAR = 0xFF07080A.toInt()
}
