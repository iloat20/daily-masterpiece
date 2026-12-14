package com.dailymasterpiece.app.widget
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.net.toUri
import android.os.Bundle
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.PreviewSizeMode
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
import com.dailymasterpiece.app.appClock
import com.dailymasterpiece.app.notify.DailyNotifier
import com.dailymasterpiece.app.domain.ImageFitPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt
class ArtworkWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val previewSizeMode: PreviewSizeMode = SizeMode.Responsive( setOf(DpSize(250.dp, 110.dp), DpSize(320.dp, 150.dp)) )
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
        val frame = frameOf(context, options)
        render(context, frame) }
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetCategory)
        render(context, frameOf(context, options), preview = true) }
    private suspend fun render(context: Context, frame: Frame, preview: Boolean = false) {
        val snapshot = resolveTodaySnapshot(context)
        // NGL 的图是 CC BY-NC-ND：可以放大，但不能裁掉构图。
        val cropAllowed = ImageFitPolicy.allowsCropForUrl(snapshot?.imageUrl)
        // 日期跟着画走：不再单独读一次时钟。否则午夜前后会出现"今天的日期 + 昨天的画"，
        // 那是一个每天一毫秒宽的窗口，平时撞不上，用假时钟一推就中。
        val today = snapshot?.let { LocalDate.ofEpochDay(it.dayEpoch) } ?: LocalDate.now(context.appClock())
        val maxPhotoWidth = max(1, frame.width * PHOTO_WEIGHT_NUM / PHOTO_WEIGHT_DEN)
        var photoWidth = maxPhotoWidth
        var fetch: WidgetFetchRecord? = null
        var painting: Bitmap? = null
        if (snapshot != null) {
            val aspect = withContext(Dispatchers.IO) {
                runCatching { WidgetImageStore.sourceAspect(context, snapshot.paintingId, snapshot.imageUrl) }.getOrNull() }
            photoWidth = photoWidthFor(frame, aspect, maxPhotoWidth, cropAllowed)
            painting = withContext(Dispatchers.Default) {
                runCatching { photoFor(context, snapshot, photoWidth, frame.height, fit = !cropAllowed) }.getOrNull() }
            if (painting == null && !preview) {
                fetch = withContext(Dispatchers.IO) {
                    WidgetImageStore.fetchForRender(context, snapshot.paintingId, snapshot.imageUrl) }
                val fetchedAspect = withContext(Dispatchers.IO) {
                    runCatching { WidgetImageStore.sourceAspect(context, snapshot.paintingId, snapshot.imageUrl) }.getOrNull() }
                photoWidth = photoWidthFor(frame, fetchedAspect, maxPhotoWidth, cropAllowed)
                painting = withContext(Dispatchers.Default) {
                    runCatching { photoFor(context, snapshot, photoWidth, frame.height, fit = !cropAllowed) }.getOrNull() } } }
        val wallWidth = max(1, frame.width - photoWidth)
        val captionWidth = max(1, wallWidth - (CAPTION_PADDING_DP * frame.density).toInt())
        val photo = painting ?: withContext(Dispatchers.Default) {
            WidgetArt.placeholder(photoWidth, frame.height, frame.density) }
        val status = if (painting == null) {
            val shown = if (fetch?.state == WidgetFetchState.READY) {
                WidgetFetchState.NOT_IMAGE
            } else {
                fetch?.state }
            WidgetCopy.fetchStatus( state = shown, detail = fetch?.detail.orEmpty(), atMillis = fetch?.atMillis ?: 0L, nowMillis = context.appClock().millis() )
        } else {
            "" }
        if (!preview) {
            // Rendering must never fail because a follow-up enqueue did: the panel
            // is already composed by this point and the worker picks the rest up.
            try {
                if (painting == null) {
                    WidgetSchedule.refreshNow(context)
                    // 一次渲染失败不该让面板永远停在「取图中…」：隔一会儿自己再试。
                    WidgetSchedule.refreshSoon(context, snapshot?.paintingId ?: -1)
                } else {
                    WidgetSchedule.prewarmIfNeeded(context) }
            } catch (_: Exception) {
                Log.w(TAG, "follow-up widget work could not be queued") } }
        val wall = withContext(Dispatchers.Default) {
            WidgetArt.wall(wallWidth, frame.height, frame.density) }
        val title = snapshot?.title?.let(WidgetCopy::quoted).orEmpty()
        val artist = snapshot?.artist.orEmpty()
        val museum = snapshot?.museum.orEmpty()
        val year = snapshot?.year.orEmpty()
        val credit = WidgetCopy.credit(artist, year)
        val dateText = WidgetCopy.date(today)
        val weekdayText = WidgetCopy.weekday(today)
        val density = frame.density
        val textDensity = frame.textDensity
        val measureWidth = (captionWidth * MEASURE_SLACK).toInt().coerceAtLeast(1)
        val creditSp = WidgetType.fit(credit, measureWidth, textDensity, CREDIT_MAX_SP, CREDIT_MIN_SP, 1, bold = false)
        val museumSp = WidgetType.fit(museum, measureWidth, textDensity, MUSEUM_MAX_SP, MUSEUM_MIN_SP, 2, bold = false)
        val museumLines = WidgetType.lines(museum, measureWidth, textDensity, museumSp, bold = false).coerceAtMost(2)
        fun rowPx(sp: Float, bold: Boolean = false) = WidgetType.lineHeight(textDensity, sp, bold).toFloat()
        val reservedPx = (CAPTION_TOP_DP + CAPTION_BOTTOM_DP + TITLE_GAP_DP + CREDIT_GAP_DP + FOOTER_GAP_DP) * density +
            rowPx(creditSp) + museumLines * rowPx(museumSp) + rowPx(FOOTER_SP, bold = true)
        val titleBudgetPx = (frame.height - reservedPx).coerceAtLeast(0f)
        val titleLines = (titleBudgetPx / rowPx(TITLE_MIN_SP, bold = true)).toInt().coerceIn(2, 4)
        val titleSp = WidgetType.fit( title, measureWidth, textDensity, maxSp = TITLE_MAX_SP, minSp = TITLE_MIN_SP, maxLines = titleLines, bold = true, maxHeightPx = titleBudgetPx.toInt() )
        val creditDrawSp = minOf(creditSp, titleSp)
        val photoDp = (photoWidth / density).dp
        val wallDp = (wallWidth / density).dp
        val artworkScale = if (ImageFitPolicy.allowsCropForMuseum(museum)) ContentScale.Crop else ContentScale.Fit
        provideContent {
            val openToday = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = DailyNotifier.TODAY_DEEPLINK.toUri()
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP }
            Row( GlanceModifier.fillMaxSize().clickable(actionStartActivity(openToday))
            ) {
                Box(GlanceModifier.width(photoDp).fillMaxHeight()) {
                    Image( provider = ImageProvider(photo), contentDescription = snapshot?.title, contentScale = artworkScale, modifier = GlanceModifier.fillMaxSize() )
                    if (status.isNotBlank()) {
                        Column( GlanceModifier.fillMaxSize().padding(PHOTO_STATUS_PADDING_DP.dp)
                        ) {
                            Spacer(GlanceModifier.defaultWeight())
                            Text( status, maxLines = 1, style = TextStyle( color = ColorProvider(Color(0xB3C9A35C), Color(0xB3C9A35C)), fontSize = PHOTO_STATUS_SP.sp, fontFamily = FontFamily.SansSerif )
                            ) } } }
                Box(GlanceModifier.width(wallDp).fillMaxHeight()) {
                    Box(GlanceModifier.fillMaxSize()) {
                        Image( provider = ImageProvider(wall), contentDescription = null, contentScale = artworkScale, modifier = GlanceModifier.fillMaxSize() )
                        Column( GlanceModifier.fillMaxSize().padding( start = CAPTION_START_DP.dp, end = CAPTION_END_DP.dp, top = CAPTION_TOP_DP.dp, bottom = CAPTION_BOTTOM_DP.dp )
                        ) {
                            Text( title, maxLines = titleLines, style = TextStyle( color = ColorProvider(Color.White, Color.White), fontSize = titleSp.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif )
                            )
                            Spacer(GlanceModifier.height(TITLE_GAP_DP.dp))
                            if (credit.isNotBlank()) {
                                Text( credit, maxLines = 1, style = TextStyle( color = ColorProvider(Color(0xFFDDD7C9), Color(0xFFDDD7C9)), fontSize = creditDrawSp.sp, fontFamily = FontFamily.SansSerif ) )
                                Spacer(GlanceModifier.height(CREDIT_GAP_DP.dp)) }
                            if (museum.isNotBlank()) {
                                Text( museum, maxLines = 2, style = TextStyle( color = ColorProvider(Color(0xFFB8B2A6), Color(0xFFB8B2A6)), fontSize = museumSp.sp, fontFamily = FontFamily.SansSerif )
                                ) }
                            Spacer(GlanceModifier.defaultWeight())
                            Spacer(GlanceModifier.height(FOOTER_GAP_DP.dp))
                            Row(GlanceModifier.fillMaxWidth()) {
                                Text( dateText, maxLines = 1, modifier = GlanceModifier.defaultWeight(), style = TextStyle( color = ColorProvider(Color.White, Color.White), fontSize = FOOTER_SP.sp,
                                        fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif ) )
                                Text( weekdayText, maxLines = 1, style = TextStyle( color = ColorProvider(Color.White, Color.White), fontSize = FOOTER_SP.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif
                                    )
                                ) } } } } } } }
    private fun photoWidthFor(frame: Frame, aspect: Float?, maxPhotoWidth: Int, cropAllowed: Boolean): Int =
        photoBoxWidth(frame.width, frame.height, aspect, cropAllowed)
    private fun photoFor(context: Context, snapshot: WidgetSnapshot, width: Int, height: Int, fit: Boolean): Bitmap? {
        // 缓存按"槽位 + 图片地址指纹"取键：同一个槽位换了画，键就变，旧照片不会被复用。
        val token = artKey(snapshot.paintingId, snapshot.imageUrl)
        val target = cacheFile(context, token, width, height, fit)
        if (target.isFile) {
            BitmapFactory.decodeFile(target.absolutePath)?.let { return it }
            target.delete() }
        // 先借首页那份按 url 缓存的原件：同一张画、同一个文件，不会出现"字新图旧"。
        val source = WidgetImageStore.decodeDaily(context, snapshot.imageUrl)
            ?: WidgetImageStore.decodeSource(context, snapshot.paintingId, snapshot.imageUrl)
        if (source == null) {
            WidgetImageStore.dropSource(context, snapshot.paintingId, snapshot.imageUrl)
        } else {
            val composed = try {
                WidgetArt.photo(source, width, height, fit = fit)
            } finally {
                if (!source.isRecycled) source.recycle() }
            writeCrop(target, token, composed)
            return composed }
        return widgetDir(context).listFiles()
            ?.firstOrNull { it.name.startsWith("${token}_") }
            ?.let { BitmapFactory.decodeFile(it.absolutePath) } }
    private fun writeCrop(target: File, token: String, bitmap: Bitmap) {
        try {
            val tmp = File(target.parentFile, target.name + ".part")
            tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            if (!tmp.renameTo(target) && tmp.isFile) {
                target.delete()
                tmp.renameTo(target) }
            target.parentFile?.listFiles()
                ?.filter {
                    it.name.startsWith("${token}_") &&
                        it != target && !it.name.contains(".part") }
                ?.forEach { it.delete() }
        } catch (_: Exception) {
            // A missing crop only costs a re-compose on the next render.
        } }
    private fun frameOf(context: Context, options: Bundle): Frame {
        val metrics = context.resources.displayMetrics
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        val width = (widthDp.coerceIn(180, 640) * metrics.density).toInt()
        val height = (heightDp.coerceIn(90, 320) * metrics.density).toInt()
        val fontScale = context.resources.configuration.fontScale
        return Frame(max(width, 1), max(height, 1), metrics.density, metrics.density * fontScale) } }
class ArtworkWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ArtworkWidget()
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // 覆盖安装与开机之后，主屏上留的还是上一版渲染出来的那张砖：
        // 标题可能已经是新画，图却还是旧的。这里主动重绘一次，不等下一次翻转。
        when (intent.action) {
            Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_BOOT_COMPLETED ->
                runCatching { WidgetSchedule.refreshAfterInstall(context) }
                    .onFailure { Log.w(TAG, "post-install widget refresh skipped", it) }
            else -> Unit } }
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSchedule.ensureDaily(context)
        WidgetSchedule.refreshNow(context)
        WidgetSchedule.publishPreviews(context) }
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetSchedule.cancelDaily(context) } }
private fun widgetDir(context: Context): File =
    File(context.noBackupFilesDir, "widget").apply { mkdirs() }
private fun cacheFile(context: Context, token: String, width: Int, height: Int, fit: Boolean = false): File =
    File(widgetDir(context), "${token}_${width}x${height}${if (fit) "_fit" else ""}_v$WIDGET_RENDER_VERSION.jpg")
/**
 * 照片栏宽度（像素）。可裁切的作品在 [52%, 70%] 之间按画布比例取值并居中裁切；
 * 不可裁切（NGL 的 CC BY-NC-ND）的作品严格按比例，宁可窄一点也不切构图。
 */
internal fun photoBoxWidth(frameWidth: Int, frameHeight: Int, aspect: Float?, cropAllowed: Boolean): Int {
    val maxWidth = max(1, frameWidth * PHOTO_WEIGHT_NUM / PHOTO_WEIGHT_DEN)
    val minWidth = max(1, frameWidth * PHOTO_MIN_WEIGHT_NUM / PHOTO_MIN_WEIGHT_DEN).coerceAtMost(maxWidth)
    if (aspect == null || !aspect.isFinite() || aspect <= 0f) return maxWidth
    val wanted = (frameHeight * aspect).roundToInt().coerceIn(1, maxWidth)
    return if (cropAllowed) wanted.coerceIn(minWidth, maxWidth) else wanted }

private data class Frame(val width: Int, val height: Int, val density: Float, val textDensity: Float)
private const val PHOTO_WEIGHT_NUM = 7
private const val PHOTO_WEIGHT_DEN = 10
/** 可裁切的画作至少占一半面板宽：小组件的主角是画，不是砖墙。 */
private const val PHOTO_MIN_WEIGHT_NUM = 52
private const val PHOTO_MIN_WEIGHT_DEN = 100
private const val PHOTO_STATUS_SP = 8.5f
private const val PHOTO_STATUS_PADDING_DP = 14f
private const val MEASURE_SLACK = 0.97f
private const val CAPTION_START_DP = 12f
private const val CAPTION_END_DP = 10f
private const val CAPTION_PADDING_DP = CAPTION_START_DP + CAPTION_END_DP
private const val CAPTION_TOP_DP = 10f
private const val CAPTION_BOTTOM_DP = 8f
private const val TITLE_GAP_DP = 4f
private const val CREDIT_GAP_DP = 3f
private const val FOOTER_GAP_DP = 4f
private const val TITLE_MAX_SP = 14f
private const val TITLE_MIN_SP = 9f
private const val CREDIT_MAX_SP = 9.5f
private const val CREDIT_MIN_SP = 7.5f
private const val MUSEUM_MAX_SP = 9f
private const val MUSEUM_MIN_SP = 7f
private const val FOOTER_SP = 11f
private const val TAG = "ArtworkWidget"
