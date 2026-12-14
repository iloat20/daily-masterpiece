package com.dailymasterpiece.app.widget
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.net.toUri
import android.os.Bundle
import android.util.Log
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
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
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import com.dailymasterpiece.app.MainActivity
import com.dailymasterpiece.app.appClock
import com.dailymasterpiece.app.notify.DailyNotifier
import com.dailymasterpiece.app.domain.ImageFitPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
        var fetch: WidgetFetchRecord? = null
        var aspect: Float? = null
        var source: Bitmap? = null
        if (snapshot != null) {
            aspect = withContext(Dispatchers.IO) {
                runCatching { WidgetImageStore.sourceAspect(context, snapshot.paintingId, snapshot.imageUrl) }.getOrNull() }
            source = withContext(Dispatchers.Default) { loadSource(context, snapshot) }
            if (source == null && !preview) {
                // 取图失败也要把这张砖画出来，状态行说明原因，面板本身不空着。
                fetch = withContext(Dispatchers.IO) {
                    WidgetImageStore.fetchForRender(context, snapshot.paintingId, snapshot.imageUrl) }
                aspect = withContext(Dispatchers.IO) {
                    runCatching { WidgetImageStore.sourceAspect(context, snapshot.paintingId, snapshot.imageUrl) }.getOrNull() }
                source = withContext(Dispatchers.Default) { loadSource(context, snapshot) } } }
        val status = if (source == null) {
            val shown = if (fetch?.state == WidgetFetchState.READY) WidgetFetchState.NOT_IMAGE else fetch?.state
            WidgetCopy.fetchStatus( state = shown, detail = fetch?.detail.orEmpty(), atMillis = fetch?.atMillis ?: 0L, nowMillis = context.appClock().millis() )
        } else {
            "" }
        if (!preview) {
            // Rendering must never fail because a follow-up enqueue did: the panel
            // is already composed by this point and the worker picks the rest up.
            try {
                if (source == null) {
                    WidgetSchedule.refreshNow(context)
                    // 一次渲染失败不该让面板永远停在「取图中…」：隔一会儿自己再试。
                    WidgetSchedule.refreshSoon(context, snapshot?.paintingId ?: -1)
                } else {
                    WidgetSchedule.prewarmIfNeeded(context) }
            } catch (_: Exception) {
                Log.w(TAG, "follow-up widget work could not be queued") } }
        val panel = withContext(Dispatchers.Default) {
            WidgetPanel.compose(
                frame = frame,
                photo = source,
                aspect = aspect,
                cropAllowed = cropAllowed,
                title = snapshot?.title?.let(WidgetCopy::quoted).orEmpty(),
                credit = WidgetCopy.credit(snapshot?.artist.orEmpty(), snapshot?.year.orEmpty()),
                museum = snapshot?.museum.orEmpty(),
                date = WidgetCopy.date(today),
                weekday = WidgetCopy.weekday(today),
                status = status,
            ) }
        source?.let { if (!it.isRecycled) it.recycle() }
        provideContent {
            val openToday = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = DailyNotifier.TODAY_DEEPLINK.toUri()
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP }
            // 一块位图、一个 Image：比例由 [WidgetPanel] 定死，launcher 给多大就填多大。
            Image(
                provider = ImageProvider(panel),
                contentDescription = snapshot?.title,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(openToday)),
            ) } }

    /** 首页与小组件共用同一份按 url 缓存的原件，取不到才回落小组件自己的副本。 */
    private suspend fun loadSource(context: Context, snapshot: WidgetSnapshot): Bitmap? =
        withContext(Dispatchers.Default) {
            runCatching {
                WidgetImageStore.decodeDaily(context, snapshot.imageUrl)
                    ?: WidgetImageStore.decodeSource(context, snapshot.paintingId, snapshot.imageUrl)
            }.getOrNull() }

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

private const val TAG = "ArtworkWidget"
