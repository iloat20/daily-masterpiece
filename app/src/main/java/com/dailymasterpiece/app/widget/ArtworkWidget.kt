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
 * bitmap work stays inside [provideGlance] on a background dispatcher.
 *
 * The painting normally comes from the disk cache, filled by
 * [WidgetUpdateWorker] and [WidgetSchedule.refreshInline]. When the cache is
 * empty the composition spends a bounded moment on the network itself
 * ([WidgetImageStore.RENDER_FETCH_BUDGET_MS]) instead of trusting a scheduled
 * job that this device may never run — and if even that fails, the placeholder
 * says why.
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

        // Two fetchers, one disk. The worker gets a worker's budget and warms
        // tomorrow; the composition gets a bounded last resort. The render
        // only pays for the network when the cache is empty — the normal tick
        // still reads prefs, decodes a crop and bakes the wall.
        //
        // The composition-side fetch exists because WorkManager is not a
        // guarantee on every launcher/OEM: a frozen job queue leaves the panel
        // on the placeholder indefinitely, while the launcher keeps calling
        // this method every half hour. Four seconds of bounded download is
        // cheaper than a painting that never appears.
        val paintingReady = snapshot != null && WidgetImageStore.hasSource(context, snapshot.paintingId)
        val fetch = if (snapshot != null && !paintingReady) {
            withContext(Dispatchers.IO) {
                WidgetImageStore.fetchForRender(context, snapshot.paintingId, snapshot.imageUrl)
            }
        } else {
            null
        }
        val painting = withContext(Dispatchers.Default) {
            runCatching { snapshot?.let { photoFor(context, it, photoWidth, frame.height) } }.getOrNull()
        }
        val photo = painting ?: withContext(Dispatchers.Default) {
            WidgetArt.placeholder(photoWidth, frame.height, frame.density)
        }

        // What the empty panel is waiting for. Only printed on the
        // placeholder; a painting needs no caption.
        val status = if (painting == null) {
            WidgetCopy.fetchStatus(
                state = fetch?.state,
                detail = fetch?.detail.orEmpty(),
                atMillis = fetch?.atMillis ?: 0L,
                nowMillis = System.currentTimeMillis()
            )
        } else {
            ""
        }

        when {
            // The worker is the one with minutes, with every candidate and the
            // tomorrow pre-warm; hand it the retry instead of spending the
            // next tick's budget here.
            painting == null -> runCatching { WidgetSchedule.refreshNow(context) }
            // Painted: spend the wake-up on tomorrow, so the midnight flip is
            // disk-only.
            else -> runCatching { WidgetSchedule.prewarmIfNeeded(context) }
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
                    if (status.isNotBlank()) {
                        // The gallery placeholder already reads as "no image";
                        // one line of label text turns it into a reason.
                        Column(
                            GlanceModifier.fillMaxSize()
                                .padding(PHOTO_STATUS_PADDING_DP.dp)
                        ) {
                            Spacer(GlanceModifier.defaultWeight())
                            Text(
                                status,
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(Color(0xB3C9A35C), Color(0xB3C9A35C)),
                                    fontSize = PHOTO_STATUS_SP.sp,
                                    fontFamily = FontFamily.Serif
                                )
                            )
                        }
                    }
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
 * The photo takes seven tenths of the widget; the wall keeps three.
 *
 * This is the owner's call (2026-11-26) and it is the widest the painting has
 * been: at 4x2 the photo is ~748px of 1068, the wall ~320px. The caption
 * column is consequently the narrowest constraint in the widget — 88dp of
 * text width — so the title's fit floor (9sp) and its four-line budget are
 * what keep a long English title off an ellipsis. Widening the photo further
 * would trade the label for the picture; three tenths is the floor.
 */
private const val PHOTO_WEIGHT_NUM = 7
private const val PHOTO_WEIGHT_DEN = 10

/**
 * The waiting line on the placeholder. Small and gold on the dark ground:
 * readable at 4x2 without competing with the wall label, and gone the moment
 * the painting is there. The bottom padding clears the placeholder's 12dp
 * frame, so the line sits inside the picture rather than on the hairline.
 */
private const val PHOTO_STATUS_SP = 8.5f
private const val PHOTO_STATUS_PADDING_DP = 14f

/**
 * Shave the measuring column by a few percent. StaticLayout here and the
 * launcher's TextView can break a line differently by a hair, and the loser is a
 * whole word plus an ellipsis — which is exactly the bug this guards against.
 */
private const val MEASURE_SLACK = 0.97f

/**
 * Caption column padding, horizontal; CAPTION_PADDING_DP is what it costs in width.
 * Two dp were given back when the split went 1:1 -> 7:3: at 88dp of text width,
 * every dp of gutter is a character of title.
 */
private const val CAPTION_START_DP = 12f
private const val CAPTION_END_DP = 10f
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
