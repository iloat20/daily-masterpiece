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
        val titleSp = WidgetType.fit(title, captionWidth, frame.density, 14f, 10f, 2, bold = true)
        val artist = pick?.painting?.artist.orEmpty()
        val artistSp = WidgetType.fit(artist, captionWidth, frame.density, 10f, 8f, 1, bold = false)
        val museum = pick?.painting?.museum.orEmpty()
        // The full institution name is allowed two lines; the year gets its own
        // line so neither can ellipsise the other away.
        val museumSp = WidgetType.fit(museum, captionWidth, frame.density, 9f, 7f, 2, bold = false)
        val year = pick?.painting?.year.orEmpty()
        val dateText = WidgetCopy.date(today)
        val weekdayText = WidgetCopy.weekday(today)

        if (pick != null && source != null) {
            prefs.edit().putString(signatureKey, signature).apply()
        }

        // Sizes the panels were baked at, replayed as dp inside the layout.
        val density = frame.density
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
                // The wall carries the whole label. Its last row sits directly
                // under the artwork's year: date flush left, weekday flush right.
                Box(GlanceModifier.width(wallDp).fillMaxHeight()) {
                    Box(GlanceModifier.fillMaxSize()) {
                        Image(
                            provider = ImageProvider(wall),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = GlanceModifier.fillMaxSize()
                        )
                        Column(
                            GlanceModifier.fillMaxWidth()
                                .padding(start = 13.dp, end = 11.dp, top = 9.dp, bottom = 7.dp)
                        ) {
                            Text(
                                title,
                                maxLines = 2,
                                style = TextStyle(
                                    color = ColorProvider(Color.White, Color.White),
                                    fontSize = titleSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Serif
                                )
                            )
                            Box(
                                GlanceModifier.padding(vertical = 5.dp)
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
                                Spacer(GlanceModifier.height(3.dp))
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
                            }
                            if (year.isNotBlank()) {
                                Text(
                                    year,
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFFB8B2A6), Color(0xFFB8B2A6)),
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Serif
                                    )
                                )
                            }
                            Spacer(GlanceModifier.height(5.dp))
                            Row(GlanceModifier.fillMaxWidth()) {
                                Text(
                                    dateText,
                                    maxLines = 1,
                                    modifier = GlanceModifier.defaultWeight(),
                                    style = TextStyle(
                                        color = ColorProvider(Color.White, Color.White),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Serif
                                    )
                                )
                                Text(
                                    weekdayText,
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = ColorProvider(Color.White, Color.White),
                                        fontSize = 11.sp,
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

/** Change when WidgetArt.photo/wall output changes, to invalidate stored crops. */
private const val RENDER_VERSION = 2

/** The photo panel is 1.5 of 2.5 columns — the old layout's 3:5 weight. */
private const val PHOTO_WEIGHT_NUM = 3
private const val PHOTO_WEIGHT_DEN = 5

/** Caption column padding: 13dp start + 11dp end. */
private const val CAPTION_PADDING_DP = 24f

/** Downloaded once at 1000px: enough for a 4x2 panel on any density, small enough to cache. */
private const val SOURCE_PX = 1000
