package com.dailymasterpiece.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.dailymasterpiece.app.MainActivity
import com.dailymasterpiece.app.data.db.AppDatabase
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.db.SeedImporter
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.repo.DailyRepository
import com.dailymasterpiece.app.data.repo.RoomHistorySource
import com.dailymasterpiece.app.data.repo.RoomPaintingSource
import com.dailymasterpiece.app.data.repo.RoomPoemSource
import com.dailymasterpiece.app.notify.DailyNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import java.io.File
import java.time.LocalDate
import kotlin.math.max

/**
 * The 4x2 "today's painting" widget, rendered with Glance.
 *
 * [SizeMode.Exact] re-runs [provideGlance] at the widget's real pixel size —
 * and again on every resize — which is what the hand-baked panels need. All
 * heavy work happens inside [provideGlance] (the composition itself only
 * places already-decoded bitmaps), keeping bitmap work off the main thread.
 */
class ArtworkWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
        val frame = frameOf(context, options)
        val today = LocalDate.now()

        // Re-rendering an unchanged widget would decode and re-compose two
        // bitmaps for nothing: skip the network when the day and size are the
        // same, and lean on the on-disk crop cache instead.
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Bump RENDER_VERSION whenever WidgetArt changes: the on-disk crop is
        // keyed by painting+size only, so a same-day upgrade would otherwise
        // keep showing a bitmap baked with the old panel treatment.
        val signature = "$RENDER_VERSION|${today.toEpochDay()}|${frame.width}x${frame.height}"
        // One global signature made two differently sized widgets invalidate
        // each other on every refresh, defeating the crop cache entirely.
        val signatureKey = "${KEY_SIGNATURE}_$appWidgetId"
        val changed = prefs.getString(signatureKey, null) != signature

        // provideGlance can be reached from a system broadcast as well as the
        // WorkManager path: keep DB work and bitmap baking off that thread.
        val pick = withContext(Dispatchers.Default) {
            try {
                val db = AppDatabase.get(context)
                SeedImporter.importIfNeeded(context, db)
                val repo = DailyRepository(
                    RoomPaintingSource(db.paintingDao()),
                    RoomPoemSource(db.poemDao()),
                    RoomHistorySource(db.historyDao()),
                    kotlinx.coroutines.CompletableDeferred(Unit)
                )
                if (repo.hasData()) repo.pickFor(repo.todayEpochDay()) else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "could not prepare today's pick for the widget", e)
                null
            }
        }

        var source: Bitmap? = null
        if (pick != null && changed) source = loadPainting(context, pick.painting)

        val photoWidth = max(1, frame.width * PHOTO_WEIGHT_NUM / PHOTO_WEIGHT_DEN)
        val wallWidth = max(1, frame.width - photoWidth)
        val captionWidth = max(1, frame.width - photoWidth - (CAPTION_PADDING_DP * frame.density).toInt())

        val photo = withContext(Dispatchers.Default) {
            if (pick != null) {
                photoFor(context, pick.painting, source, photoWidth, frame.height)
                    ?: WidgetArt.placeholder(photoWidth, frame.height, frame.density)
            } else {
                WidgetArt.placeholder(photoWidth, frame.height, frame.density)
            }
        }
        val wall = withContext(Dispatchers.Default) {
            WidgetArt.wall(wallWidth, frame.height, frame.density)
        }

        val title = pick?.painting?.title?.let(WidgetCopy::quoted).orEmpty()
        val artist = pick?.painting?.artist.orEmpty()
        val museum = pick?.painting?.museum.orEmpty()
        val year = pick?.painting?.year.orEmpty()
        val dateText = WidgetCopy.date(today)
        val weekdayText = WidgetCopy.weekday(today)

        val density = frame.density
        val artistFit = WidgetType.fit(artist, captionWidth, density, ARTIST_MAX_SP, ARTIST_MIN_SP, 1, bold = false)
        // The full institution name is allowed two lines; the year gets its own
        // line so neither can ellipsise the other away.
        val museumSp = WidgetType.fit(museum, captionWidth, density, MUSEUM_MAX_SP, MUSEUM_MIN_SP, 2, bold = false)
        val museumLines = WidgetType.lines(museum, captionWidth, density, museumSp, bold = false).coerceAtMost(2)

        // The label is a fixed stack: title, rule, artist, museum, year, and the
        // date footer pinned to the bottom. Price the rows below the title
        // first, then let the leftover height decide the title's line budget —
        // a Column that runs out of height clips its last child, and that child
        // is the date.
        fun linePx(sp: Float) = sp * density * LINE_SPACING
        val reservedPx = (CAPTION_TOP_DP + CAPTION_BOTTOM_DP + RULE_BLOCK_DP + ARTIST_GAP_DP +
            MUSEUM_GAP_DP + FOOTER_GAP_DP) * density +
            linePx(artistFit) + museumLines * linePx(museumSp) +
            linePx(YEAR_SP) + linePx(FOOTER_SP)
        // The largest size three lines could use and still clear the footer.
        val threeLineSp = (frame.height - reservedPx) / (3 * density * LINE_SPACING)
        val titleLines = if (threeLineSp >= TITLE_MIN_SP) 3 else 2
        val titleSp = WidgetType.fit(
            title,
            captionWidth,
            density,
            maxSp = if (titleLines == 3) minOf(TITLE_MAX_SP, threeLineSp) else TITLE_MAX_SP,
            minSp = TITLE_MIN_SP,
            maxLines = titleLines,
            bold = true
        )
        // A title that had to shrink for a third line must still outrank the
        // artist, or the label reads bottom-up on long-title days.
        val artistSp = minOf(artistFit, titleSp)

        if (pick != null && source != null) {
            prefs.edit().putString(signatureKey, signature).apply()
        }

        // Sizes the panels were baked at, replayed as dp inside the layout.
        val photoDp = (photoWidth / density).dp
        val wallDp = (wallWidth / density).dp

        provideContent {
            // A bare class-only action has no Intent data, so tapping the
            // widget while MainActivity was already on top went to onNewIntent
            // and never switched back to 今日. Reuse the notification deeplink.
            val openToday = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(DailyNotifier.TODAY_DEEPLINK)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            Row(
                GlanceModifier.fillMaxSize()
                    .clickable(actionStartActivity(openToday))
            ) {
                // The painting stands alone: no date or caption is laid over it.
                Box(GlanceModifier.width(photoDp).fillMaxHeight()) {
                    Image(
                        provider = ImageProvider(photo),
                        contentDescription = pick?.painting?.title,
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier.fillMaxSize()
                    )
                }
                // The wall carries the whole label: the artwork's caption sits
                // at the top, the date footer is pinned to the bottom edge, and
                // whatever height is left over becomes the gap between them.
                Box(GlanceModifier.width(wallDp).fillMaxHeight()) {
                    Box(GlanceModifier.fillMaxSize()) {
                        Image(
                            provider = ImageProvider(wall),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = GlanceModifier.fillMaxSize()
                        )
                        Column(
                            GlanceModifier.fillMaxSize()
                                .padding(
                                    start = CAPTION_START_DP.dp,
                                    end = CAPTION_END_DP.dp,
                                    top = CAPTION_TOP_DP.dp,
                                    bottom = CAPTION_BOTTOM_DP.dp
                                )
                        ) {
                            Text(
                                title,
                                maxLines = titleLines,
                                style = TextStyle(
                                    color = ColorProvider(Color.White, Color.White),
                                    fontSize = titleSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Serif
                                )
                            )
                            Box(
                                GlanceModifier.padding(vertical = RULE_GAP_DP.dp)
                                    .height(1.dp)
                                    .background(ColorProvider(Color(0xFF4A463F), Color(0xFF4A463F)))
                            ) {}
                            if (artist.isNotBlank()) {
                                Text(
                                    artist,
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFFDDD7C9), Color(0xFFDDD7C9)),
                                        fontSize = artistSp.sp,
                                        fontFamily = FontFamily.Serif
                                    )
                                )
                                Spacer(GlanceModifier.height(ARTIST_GAP_DP.dp))
                            }
                            if (museum.isNotBlank()) {
                                Text(
                                    museum,
                                    maxLines = 2,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFFB8B2A6), Color(0xFFB8B2A6)),
                                        fontSize = museumSp.sp,
                                        fontFamily = FontFamily.Serif
                                    )
                                )
                                Spacer(GlanceModifier.height(MUSEUM_GAP_DP.dp))
                            }
                            if (year.isNotBlank()) {
                                Text(
                                    year,
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFFB8B2A6), Color(0xFFB8B2A6)),
                                        fontSize = YEAR_SP.sp,
                                        fontFamily = FontFamily.Serif
                                    )
                                )
                            }
                            // Eats the leftover height, so the footer always
                            // lands on the bottom edge instead of trailing the
                            // year wherever the caption happens to end.
                            Spacer(GlanceModifier.defaultWeight())
                            Spacer(GlanceModifier.height(FOOTER_GAP_DP.dp))
                            Row(GlanceModifier.fillMaxWidth()) {
                                Text(
                                    dateText,
                                    maxLines = 1,
                                    modifier = GlanceModifier.defaultWeight(),
                                    style = TextStyle(
                                        color = ColorProvider(Color.White, Color.White),
                                        fontSize = FOOTER_SP.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Serif
                                    )
                                )
                                Text(
                                    weekdayText,
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = ColorProvider(Color.White, Color.White),
                                        fontSize = FOOTER_SP.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Serif
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /** Downloaded, then centre-cropped to the panel. Falls back to the last render; null when neither exists. */
    private fun photoFor(context: Context, painting: Painting, source: Bitmap?, width: Int, height: Int): Bitmap? {
        if (source != null && !source.isRecycled) {
            val composed = WidgetArt.photo(source, width, height)
            val target = cacheFile(context, painting, width, height)
            runCatching {
                target.outputStream().use {
                    composed.compress(Bitmap.CompressFormat.JPEG, 88, it)
                }
                // SizeMode.Exact creates a new WxH file on every resize; keep
                // only the current crop for this painting.
                target.parentFile?.listFiles()
                    ?.filter { it.name.startsWith("${painting.id}_") && it != target }
                    ?.forEach { it.delete() }
            }
            return composed
        }
        val cached = cacheFile(context, painting, width, height)
        if (cached.exists()) {
            BitmapFactory.decodeFile(cached.absolutePath)?.let { return it }
        }
        return null
    }

    private suspend fun loadPainting(context: Context, painting: Painting): Bitmap? = try {
        val request = ImageRequest.Builder(context)
            .data(CommonsImage.sizedUrl(painting.commonsUrl, SOURCE_PX))
            .allowHardware(false)
            .size(SOURCE_PX)
            .build()
        val result = context.imageLoader.execute(request)
        (result as? SuccessResult)?.image?.toBitmap()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "could not load ${painting.id} for the widget", e)
        null
    }

    private fun frameOf(context: Context, options: Bundle): Frame {
        val metrics = context.resources.displayMetrics
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        val width = (widthDp.coerceIn(180, 640) * metrics.density).toInt()
        val height = (heightDp.coerceIn(90, 320) * metrics.density).toInt()
        return Frame(max(width, 1), max(height, 1), metrics.density)
    }
}

/** The system entry point: placement and resize events land here. */
class ArtworkWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ArtworkWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        // Only pay for a daily wake-up while at least one widget exists.
        WidgetSchedule.ensureDaily(context)
        WidgetSchedule.refreshNow(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetSchedule.cancelDaily(context)
    }
}

private fun cacheFile(context: Context, painting: Painting, width: Int, height: Int): File =
    File(File(context.cacheDir, "widget").apply { mkdirs() }, "${painting.id}_${width}x${height}_v$RENDER_VERSION.jpg")

private data class Frame(val width: Int, val height: Int, val density: Float)

private val TAG = "ArtworkWidget"
private const val PREFS = "artwork_widget"
private const val KEY_SIGNATURE = "rendered_signature"

/**
 * Change when WidgetArt.photo/wall output changes — or when the panel geometry
 * moves, which reshapes the crop — so stored bitmaps are not reused.
 */
private const val RENDER_VERSION = 3

/**
 * The photo takes 11 of 20 columns. The old 3:5 split left the caption too
 * narrow for a long English title: three lines still ellipsised, and the label
 * looked crammed against the wall. The art keeps the larger half.
 */
private const val PHOTO_WEIGHT_NUM = 11
private const val PHOTO_WEIGHT_DEN = 20

/** Caption column padding, horizontal; CAPTION_PADDING_DP is what it costs in width. */
private const val CAPTION_START_DP = 14f
private const val CAPTION_END_DP = 12f
private const val CAPTION_PADDING_DP = CAPTION_START_DP + CAPTION_END_DP

/** Caption column padding, vertical. */
private const val CAPTION_TOP_DP = 10f
private const val CAPTION_BOTTOM_DP = 8f

/** Hairline under the title: the 1dp rule plus [RULE_GAP_DP] above and below. */
private const val RULE_GAP_DP = 6f
private const val RULE_BLOCK_DP = 1f + RULE_GAP_DP * 2

private const val ARTIST_GAP_DP = 3f
private const val MUSEUM_GAP_DP = 2f

/** Breathing room the weighted spacer guarantees even when the frame is short. */
private const val FOOTER_GAP_DP = 4f

private const val TITLE_MAX_SP = 14f
private const val TITLE_MIN_SP = 9f
private const val ARTIST_MAX_SP = 9.5f
private const val ARTIST_MIN_SP = 7.5f
private const val MUSEUM_MAX_SP = 9f
private const val MUSEUM_MIN_SP = 7f
private const val YEAR_SP = 9f
private const val FOOTER_SP = 11f

/** Serif line height runs ~1.2x the point size; 1.25 keeps the height budget honest. */
private const val LINE_SPACING = 1.25f

/** Downloaded once at 1000px: enough for a 4x2 panel on any density, small enough to cache. */
private const val SOURCE_PX = 1000
