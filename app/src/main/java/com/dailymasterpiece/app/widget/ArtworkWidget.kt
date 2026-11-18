package com.dailymasterpiece.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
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
import com.dailymasterpiece.app.notify.DailyNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.max

/**
 * The 4x2 "today's painting" widget, rendered with Glance.
 *
 * [SizeMode.Exact] re-runs [provideGlance] at the widget's real pixel size —
 * and again on every resize — which is what the hand-baked panels need. All
 * bitmap work stays inside [provideGlance] on a background dispatcher, and the
 * network is deliberately *not* part of it: the painting is fetched by
 * [WidgetUpdateWorker] and this composition only paints what is already cached.
 */
class ArtworkWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
        val frame = frameOf(context, options)
        val today = LocalDate.now()
        // Prefs first: on a routine tick that is the whole of the data work.
        // Room is opened only when the stored record belongs to an earlier day,
        // which is the one cold path per day — and the path that also covers a
        // nightly run WorkManager let slip past midnight under Doze.
        val snapshot = resolveTodaySnapshot(context)

        val photoWidth = max(1, frame.width * PHOTO_WEIGHT_NUM / PHOTO_WEIGHT_DEN)
        val wallWidth = max(1, frame.width - photoWidth)
        val captionWidth = max(1, frame.width - photoWidth - (CAPTION_PADDING_DP * frame.density).toInt())

        // This composition touches the disk only. Anything that waits on the
        // network here is shown by the launcher as an empty cell for the whole
        // wait — which is the "the widget takes ages to show a painting" report.
        // The download lives in WidgetUpdateWorker instead: a render paints the
        // crop already on disk, or the gallery placeholder, which reads as
        // intentional rather than broken.
        val photo = withContext(Dispatchers.Default) {
            snapshot?.let { photoFor(context, it, photoWidth, frame.height) }
                ?: WidgetArt.placeholder(photoWidth, frame.height, frame.density)
        }

        if (snapshot != null && !WidgetImageStore.hasSource(context, snapshot.paintingId)) {
            // Placement, a new day and a swept cache all land here; KEEP inside
            // refreshNow collapses the burst a resize emits into one fetch.
            runCatching { WidgetSchedule.refreshNow(context) }
        }
        val wall = withContext(Dispatchers.Default) {
            WidgetArt.wall(wallWidth, frame.height, frame.density)
        }

        val title = snapshot?.title?.let(WidgetCopy::quoted).orEmpty()
        val artist = snapshot?.artist.orEmpty()
        val museum = snapshot?.museum.orEmpty()
        val year = snapshot?.year.orEmpty()
        // Maker and date share a row: the title needs every line it can get, and
        // the year reads fine beside the name.
        val credit = WidgetCopy.credit(artist, year)
        val dateText = WidgetCopy.date(today)
        val weekdayText = WidgetCopy.weekday(today)

        val density = frame.density
        // sp is resolved against scaledDensity, not density. Measuring with the
        // raw density under-reports every line, so on a device with the system
        // font size turned up the fit promised two or three lines and the
        // launcher drew four — ending in an ellipsis that no amount of layout
        // tuning upstream could prevent.
        val textDensity = frame.textDensity
        // Measure against a slightly narrower column than the one that renders:
        // StaticLayout and the launcher's TextView can disagree by a hair at a
        // word break, and when they do the loser is a whole word plus an ellipsis.
        val measureWidth = (captionWidth * MEASURE_SLACK).toInt().coerceAtLeast(1)
        val creditSp = WidgetType.fit(credit, measureWidth, textDensity, CREDIT_MAX_SP, CREDIT_MIN_SP, 1, bold = false)
        // The full institution name is allowed two lines; the year rides with
        // the artist, so neither can ellipsise the other away.
        val museumSp = WidgetType.fit(museum, measureWidth, textDensity, MUSEUM_MAX_SP, MUSEUM_MIN_SP, 2, bold = false)
        val museumLines = WidgetType.lines(museum, measureWidth, textDensity, museumSp, bold = false).coerceAtMost(2)

        // The label is a fixed stack: credit, museum, and the date footer pinned
        // to the bottom. Price those rows first, then spend what is left on the
        // title. A Column that runs out of height clips its last child — which
        // is the date — so the line budget has to be derived, not guessed.
        fun rowPx(sp: Float, bold: Boolean = false) =
            WidgetType.lineHeight(textDensity, sp, bold).toFloat()
        val reservedPx = (CAPTION_TOP_DP + CAPTION_BOTTOM_DP + TITLE_GAP_DP + CREDIT_GAP_DP +
            FOOTER_GAP_DP) * density +
            rowPx(creditSp) + museumLines * rowPx(museumSp) + rowPx(FOOTER_SP, bold = true)
        val titleBudgetPx = (frame.height - reservedPx).coerceAtLeast(0f)
        // Two lines is the floor, four is as many as a 4x2 wall can carry: past
        // that the title would sit at the minimum size and still not fit. The
        // fit then takes the largest size that stays inside the budget, so a
        // short title is not shrunk just because a long one would be.
        val titleLines = (titleBudgetPx / rowPx(TITLE_MIN_SP, bold = true)).toInt().coerceIn(2, 4)
        val titleSp = WidgetType.fit(
            title,
            measureWidth,
            textDensity,
            maxSp = TITLE_MAX_SP,
            minSp = TITLE_MIN_SP,
            maxLines = titleLines,
            bold = true,
            maxHeightPx = titleBudgetPx.toInt()
        )
        // A title that had to shrink must still outrank the credit, or the label
        // reads bottom-up on long-title days.
        val creditDrawSp = minOf(creditSp, titleSp)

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
                        contentDescription = snapshot?.title,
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
                            // No hairline under the title any more: with the
                            // system font size turned up it cost thirteen dp of
                            // height, which is the difference between a fourth
                            // title line and an ellipsis.
                            Spacer(GlanceModifier.height(TITLE_GAP_DP.dp))
                            if (credit.isNotBlank()) {
                                Text(
                                    credit,
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFFDDD7C9), Color(0xFFDDD7C9)),
                                        fontSize = creditDrawSp.sp,
                                        fontFamily = FontFamily.Serif
                                    )
                                )
                                Spacer(GlanceModifier.height(CREDIT_GAP_DP.dp))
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
                            // Eats the leftover height, so the footer always
                            // lands on the bottom edge instead of trailing the
                            // caption wherever it happens to end.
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

    /**
     * The panel's painting, from disk only.
     *
     * Order: the exact crop already baked for this size, then a crop of the
     * cached source, then any other crop of the same painting. Null means the
     * panel keeps its placeholder until the worker has a source — never a
     * network call on the composition path.
     */
    private fun photoFor(context: Context, snapshot: WidgetSnapshot, width: Int, height: Int): Bitmap? {
        val target = cacheFile(context, snapshot.paintingId, width, height)
        if (target.isFile) {
            BitmapFactory.decodeFile(target.absolutePath)?.let { return it }
            // Unreadable crop (truncated write, a system sweep mid-file): drop
            // it so this render bakes a fresh one below.
            runCatching { target.delete() }
        }
        val source = WidgetImageStore.decodeSource(context, snapshot.paintingId)
        if (source == null) {
            // No source yet means the worker has nothing cached; a source that
            // will not decode must not keep `hasSource` true forever either.
            WidgetImageStore.dropSource(context, snapshot.paintingId)
        } else {
            val composed = WidgetArt.photo(source, width, height)
            writeCrop(target, composed)
            return composed
        }
        // A resize, or a cache sweep, can leave only another crop of the same
        // painting behind; any of them still fills this panel.
        return cacheDir(context).listFiles()
            ?.firstOrNull { it.name.startsWith("${snapshot.paintingId}_") }
            ?.let { BitmapFactory.decodeFile(it.absolutePath) }
    }

    private fun writeCrop(target: File, bitmap: Bitmap) {
        runCatching {
            // Temp + rename: the worker's updateAll and a launcher tick can bake
            // the same crop at the same time, and a reader must never pick up a
            // half-written JPEG.
            val tmp = File(target.parentFile, target.name + ".part")
            tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            if (!tmp.renameTo(target) && tmp.isFile) {
                target.delete()
                tmp.renameTo(target)
            }
            // SizeMode.Exact creates a new WxH file on every resize; keep only
            // the current crop for this painting.
            target.parentFile?.listFiles()
                ?.filter { it.name.startsWith("${target.name.substringBefore('_')}_") && it != target }
                ?.forEach { it.delete() }
        }
    }

    private fun frameOf(context: Context, options: Bundle): Frame {
        val metrics = context.resources.displayMetrics
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        val width = (widthDp.coerceIn(180, 640) * metrics.density).toInt()
        val height = (heightDp.coerceIn(90, 320) * metrics.density).toInt()
        // dp spacing does not follow the font scale, but sp does.
        val fontScale = context.resources.configuration.fontScale
        return Frame(max(width, 1), max(height, 1), metrics.density, metrics.density * fontScale)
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

private fun cacheDir(context: Context): File = File(context.cacheDir, "widget").apply { mkdirs() }

private fun cacheFile(context: Context, paintingId: Int, width: Int, height: Int): File =
    File(cacheDir(context), "${paintingId}_${width}x${height}_v$WIDGET_RENDER_VERSION.jpg")

/** [density] lays out dp, [textDensity] sizes sp — they differ by the system font scale. */
private data class Frame(val width: Int, val height: Int, val density: Float, val textDensity: Float)

/**
 * The photo takes half the widget. At three fifths the caption column was too
 * narrow for a long English title: three lines still ellipsised, and no amount
 * of line budget fixes a column that only fits nineteen characters.
 */
private const val PHOTO_WEIGHT_NUM = 1
private const val PHOTO_WEIGHT_DEN = 2

/**
 * Shave the measuring column by a few percent. StaticLayout here and the
 * launcher's TextView can break a line differently by a hair, and the loser is a
 * whole word plus an ellipsis — which is exactly the bug this guards against.
 */
private const val MEASURE_SLACK = 0.97f

/** Caption column padding, horizontal; CAPTION_PADDING_DP is what it costs in width. */
private const val CAPTION_START_DP = 14f
private const val CAPTION_END_DP = 12f
private const val CAPTION_PADDING_DP = CAPTION_START_DP + CAPTION_END_DP

/** Caption column padding, vertical. */
private const val CAPTION_TOP_DP = 10f
private const val CAPTION_BOTTOM_DP = 8f

/** Space under the title, then between the "maker · date" line and the institution. */
private const val TITLE_GAP_DP = 4f
private const val CREDIT_GAP_DP = 3f

/** Breathing room the weighted spacer guarantees even when the frame is short. */
private const val FOOTER_GAP_DP = 4f

private const val TITLE_MAX_SP = 14f
private const val TITLE_MIN_SP = 9f
private const val CREDIT_MAX_SP = 9.5f
private const val CREDIT_MIN_SP = 7.5f
private const val MUSEUM_MAX_SP = 9f
private const val MUSEUM_MIN_SP = 7f
private const val FOOTER_SP = 11f
