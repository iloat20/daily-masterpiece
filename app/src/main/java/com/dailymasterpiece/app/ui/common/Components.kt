package com.dailymasterpiece.app.ui.common
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.BitmapImage
import coil3.compose.AsyncImage
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.domain.Museums
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.theme.ThemeColors
/**
 * 墙面底色：一条极缓的竖向渐变，中段略微提亮，模拟展厅顶部的一排洗墙灯。
 * 亮度差刻意压得很小——墙是背景，不该被看见。
 */
@Composable
fun galleryBrush(wall: Color, surface: Color): Brush = remember(wall, surface) {
    Brush.verticalGradient(listOf(wall, lerp(wall, surface, 0.55f), wall))
}
fun institutionShortName(museum: String): String = Museums.shortName(museum)
/** 发丝分隔线：全 app 唯一的「线」，1dp、已含 alpha。 */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Box(modifier.fillMaxWidth().height(1.dp).background(c.hairline))
}
/**
 * 章节小标题：宽字距的中性灰小字 + 一条发丝线。
 * 不再有 accent 竖条——章节靠留白和字距区分，不靠色块。
 */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    val c = LocalThemeColors.current
    Column(modifier.padding(top = 26.dp, bottom = 10.dp)) {
        Text(title, color = c.ink, style = GalleryType.section)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = c.muted, style = GalleryType.footnote)
        }
        Spacer(Modifier.height(10.dp))
        Hairline()
    }
}
/**
 * 展签式标签：一行宽字距的小字，不带底色与圆点。
 * 之前是「圆角胶囊 + accent 圆点」，属于会被先看到的装饰；现在它只做标注。
 */
@Composable
fun SourceBadge(text: String, modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Text(text, color = c.muted, style = GalleryType.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}
/**
 * 实体装裱：深胡桃木框条 + 黄铜内线 + 斜切卡纸。全 app 唯一的画框，静态与缩放查看器共用。
 *
 * 剖面按真实画框的读法排：外缘倒角接光，两道线脚（暗槽 + 高光）把框条分成三个面，
 * 内侧压一道 3dp 哑光黄铜金线，再进 9dp 卡纸；卡纸窗口是 45° 斜切边，四角有拼缝。
 * 框条与卡纸仍是各自独立的 light 层，画作最后绘制——光只落在装裱上，不落在画布上。
 */
@Composable
fun PaintingMount( modifier: Modifier = Modifier, height: Int = 260, contentAspect: Float? = null,
                   windowShape: WindowShape = WindowShape.Rect, content: @Composable BoxScope.() -> Unit
) {
    val aspect = contentAspect?.takeIf { it > 0f }
    if (aspect == null) {
        PaintingMountBody( modifier.fillMaxWidth().height(height.dp), windowShape, content )
    } else {
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val inset = MOUNT_INSET * 2
            val windowWidth = (maxWidth - inset).coerceAtLeast(1.dp)
            val outerHeight = windowWidth / aspect + inset
            PaintingMountBody( Modifier.fillMaxWidth().height(outerHeight), windowShape, content
            ) } } }
/** 框条 / 金线 / 卡纸的单边宽度，合计就是画作窗口相对外框的内缩。
 *  2026-12-05 收两档：28dp → 20.2dp → 14dp。框只做「托住画」的活，不许喧宾夺主。 */
private val FRAME_BAND = 8.dp
private val FRAME_SLIP = 1.6.dp
private val MOUNT_MAT = 4.4.dp
private val MOUNT_INSET = FRAME_BAND + FRAME_SLIP + MOUNT_MAT
/** 框条木色：外缘迎光 / 中间基色 / 内侧反光 / 背光外缘，四条框条各按剖面渐变。 */
private val WOOD_LIT = Color(0xFF433123)
private val WOOD_BASE = Color(0xFF0A0806)
private val WOOD_INNER = Color(0xFF1B1510)
private val WOOD_DARK = Color(0xFF050404)

@Composable
private fun PaintingMountBody( modifier: Modifier, windowShape: WindowShape, content: @Composable BoxScope.() -> Unit
) {
    val c = LocalThemeColors.current
    val frameLight = Modifier.galleryLight( shape = RoundedCornerShape(2.dp), intensity = 0.68f, specularShininess = 16f, diffuseAlpha = 0.10f, bevelWidth = 3.dp )
    val matLight = Modifier.galleryLight( shape = RectangleShape, intensity = 0.40f, specularColor = c.accent.copy(alpha = 0.45f), specularShininess = 32f, diffuseAlpha = 0.07f, bevelWidth = 1.2.dp )
    Box( modifier.shadow(elevation = 7.dp, shape = RoundedCornerShape(2.dp), ambientColor = c.shadow.copy(alpha = 0.52f), spotColor = c.shadow.copy(alpha = 0.52f))
            .clip(RoundedCornerShape(2.dp))
    ) {
        // 框条：四条边各按剖面渐变（左上迎光、右下背光），线脚与金线画在光照层之上
        Box( Modifier.matchParentSize()
            .drawBehind { drawWoodBands() }
            .then(frameLight)
        ) {
            Canvas(Modifier.matchParentSize()) { drawFrameProfile(c) } }
        // 卡纸：斜切窗口，贴金线的一侧留一道暗缝
        Box(Modifier.matchParentSize().padding(FRAME_BAND + FRAME_SLIP)) {
            Box( Modifier.matchParentSize().background(c.matBoard).then(matLight) ) {
                Canvas(Modifier.matchParentSize()) { drawMatBevel(c) } } }
        // 画作最后绘制；圆形画与椭圆画在这里收成圆窗，四角那块馆拍背板才不会露出来
        Box(Modifier.matchParentSize().padding(MOUNT_INSET).clip(windowShape.composeShape())) { content() } } }
/** 窗口形状：矩形是默认，圆形画用内切圆，椭圆画按窗口长宽比取椭圆。 */
private fun WindowShape.composeShape(): androidx.compose.ui.graphics.Shape = when (this) {
    WindowShape.Rect -> RectangleShape
    WindowShape.Circle -> CircleShape
    WindowShape.Oval -> OvalWindowShape
}
/** 四条框条的剖面：垂直于每条边做「迎光—基色—反光」渐变。 */
private fun DrawScope.drawWoodBands() {
    val w = size.width
    val h = size.height
    val f = FRAME_BAND.toPx()
    drawRect( Brush.verticalGradient( 0f to WOOD_LIT, 0.55f to WOOD_BASE, 1f to WOOD_INNER, startY = 0f, endY = f ),
        Offset.Zero, Size(w, f) )
    drawRect( Brush.verticalGradient( 0f to WOOD_INNER, 0.55f to WOOD_BASE, 1f to WOOD_DARK, startY = h - f, endY = h ),
        Offset(0f, h - f), Size(w, f) )
    drawRect( Brush.horizontalGradient( 0f to WOOD_LIT, 0.55f to WOOD_BASE, 1f to WOOD_INNER, startX = 0f, endX = f ),
        Offset.Zero, Size(f, h) )
    drawRect( Brush.horizontalGradient( 0f to WOOD_INNER, 0.55f to WOOD_BASE, 1f to WOOD_DARK, startX = w - f, endX = w ),
        Offset(w - f, 0f), Size(f, h) )
}
/** 框条剖面：外倒角、一道线脚、黄铜金线、四角 45° 拼缝。
 *  8dp 的窄条只容得下一道线脚——再多就不是画框，是画框的广告。 */
private fun DrawScope.drawFrameProfile(c: ThemeColors) {
    val w = size.width
    val h = size.height
    val f = FRAME_BAND.toPx()
    val s = FRAME_SLIP.toPx()
    val hair = 1.dp.toPx()
    // 外缘倒角：上左一线高光，下右一线阴影
    val edge = 0.7.dp.toPx()
    drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, edge), Offset(w, edge), hair)
    drawLine(Color.White.copy(alpha = 0.04f), Offset(edge, 0f), Offset(edge, h), hair)
    drawLine(Color.Black.copy(alpha = 0.48f), Offset(0f, h - edge), Offset(w, h - edge), hair)
    drawLine(Color.Black.copy(alpha = 0.30f), Offset(w - edge, 0f), Offset(w - edge, h), hair)
    // 一道线脚：先暗槽再高光，让窄框条也有「刨出来的」两个面
    val step = f * 0.52f
    profileRing(step, 0.9.dp.toPx(), Color.Black.copy(alpha = 0.42f))
    profileRing(step + 1.1.dp.toPx(), 0.7.dp.toPx(), Color.White.copy(alpha = 0.06f))
    // 黄铜金线：整圈一起做上亮下暗的竖向渐变，像被同一盏顶灯照着
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(lerp(c.accent, Color.White, 0.16f), c.accent, lerp(c.accent, Color.Black, 0.50f)), startY = 0f, endY = h ),
        topLeft = Offset(f, f), size = Size(w - f * 2, h - f * 2) )
    profileRing(f, 1.dp.toPx(), Color.Black.copy(alpha = 0.55f))
    profileRing(f + s - 0.5.dp.toPx(), 0.7.dp.toPx(), Color.White.copy(alpha = 0.10f))
    // 四角拼缝
    val seam = Color.Black.copy(alpha = 0.32f)
    drawLine(seam, Offset(0f, 0f), Offset(f + s, f + s), hair)
    drawLine(seam, Offset(w, 0f), Offset(w - f - s, f + s), hair)
    drawLine(seam, Offset(0f, h), Offset(f + s, h - f - s), hair)
    drawLine(seam, Offset(w, h), Offset(w - f - s, h - f - s), hair)
}
/** 卡纸斜切：窗口边 1.3dp 的 45° 斜面，上左受光、下右背光。 */
private fun DrawScope.drawMatBevel(c: ThemeColors) {
    val w = size.width
    val h = size.height
    val hair = 1.dp.toPx()
    drawRect(Color.Black.copy(alpha = 0.55f), Offset.Zero, size, style = Stroke(hair))
    val win = MOUNT_MAT.toPx()
    val bevel = 1.3.dp.toPx()
    val top = win - bevel / 2
    val lit = lerp(c.matBoard, c.muted, 0.20f)
    val dim = lerp(c.matBoard, c.muted, 0.10f)
    drawLine(lit, Offset(top, top), Offset(w - top, top), bevel)
    drawLine(dim, Offset(top, top), Offset(top, h - top), bevel)
    drawLine(Color.Black.copy(alpha = 0.60f), Offset(top, h - top), Offset(w - top, h - top), bevel)
    drawLine(Color.Black.copy(alpha = 0.40f), Offset(w - top, top), Offset(w - top, h - top), bevel)
}
private fun DrawScope.profileRing(inset: Float, width: Float, color: Color) {
    drawRect(color, topLeft = Offset(inset, inset), size = Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(width))
}
/**
 * 下载动作：不再是通栏的 accent 实心大按钮（那是全页对比最强的一块）。
 * 改成展签末尾的一行「指引」——中性色填充、细字距、进度条只在进行时出现。
 */
@Composable
fun DownloadButton( res: String, progress: Float?, done: Boolean, modifier: Modifier = Modifier, label: String = "下载原图", onClick: () -> Unit
) {
    val c = LocalThemeColors.current
    Column(modifier.fillMaxWidth()) {
        Button( onClick = onClick, enabled = progress == null && !done, shape = RoundedCornerShape(2.dp), modifier = Modifier.fillMaxWidth().height(50.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.plate, contentColor = c.ink, disabledContainerColor = c.plate.copy(alpha = 0.6f), disabledContentColor = c.muted)
        ) {
            Icon(if (done) Icons.Outlined.Check else Icons.Outlined.Download, null, modifier = Modifier.size(15.dp), tint = if (done) c.accent else c.muted)
            Spacer(Modifier.width(10.dp))
            Text(
                when {
                    done -> "已保存到相册"
                    progress != null -> "下载中 ${(progress * 100).toInt()}%"
                    else -> label
                }, color = c.ink, style = GalleryType.action, modifier = Modifier.weight(1f)
            )
            if (!done && progress == null && res.isNotBlank()) {
                Text(res, color = c.muted, style = GalleryType.footnote, maxLines = 1) } }
        if (progress != null) {
            Spacer(Modifier.height(10.dp))
            LinearWavyProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) }, color = c.accent, trackColor = c.hairline, modifier = Modifier.fillMaxWidth().height(6.dp)
            ) } } }
@Composable
fun LoadingState(modifier: Modifier = Modifier, text: String = "正在布展…") {
    val c = LocalThemeColors.current
    Column(modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularWavyProgressIndicator( color = c.muted, trackColor = c.matte.copy(alpha = 0.25f), modifier = Modifier.size(26.dp) )
        Spacer(Modifier.height(16.dp))
        Text(text, color = c.muted, style = GalleryType.label) } }
@Composable
fun EmptyState( text: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: (() -> Unit)? = null
) {
    val c = LocalThemeColors.current
    Column(modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box( Modifier.size(44.dp).clip(RoundedCornerShape(2.dp)).background(c.plate), contentAlignment = Alignment.Center
        ) { Text("藏", color = c.muted, fontSize = 18.sp, fontFamily = GoogleSans) }
        Spacer(Modifier.height(16.dp))
        Text(text, color = c.muted, style = GalleryType.fact, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onAction) {
                Text(actionLabel, color = c.accent, style = GalleryType.action) } } } }

/** 宽高比超过 5:1 的画按手卷看：装框只会把它压成一根线。 */
const val HANDSCROLL_ASPECT = 5f

/**
 * 长卷：不装框，也不把整卷缩进一屏。
 *
 * 固定一个读得清的高度，把画铺成一条可以左右拖动的纸带，用手指一段段展开——
 * 手卷本来就是这么看的。两端用墙色轻轻渐隐，表示画面还在后面，不是被裁断了。
 */
@Composable
fun HandscrollStrip(
    url: String,
    aspect: Float,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    height: Dp = 190.dp,
    showHint: Boolean = true,
    onImageLoaded: ((Bitmap) -> Unit)? = null
) {
    val c = LocalThemeColors.current
    val state = rememberScrollState()
    val stripWidth = height * aspect.coerceAtLeast(1f)
    val requestWidth = with(LocalDensity.current) { stripWidth.toPx().toInt() }.coerceIn(720, 4096)
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
            Row(Modifier.fillMaxSize().horizontalScroll(state)) {
                AsyncImage( model = CommonsImage.sizedUrl(url, requestWidth), contentDescription = contentDescription,
                    contentScale = ContentScale.FillBounds, modifier = Modifier.height(height).width(stripWidth),
                    onSuccess = { result ->
                        (result.result.image as? BitmapImage)?.bitmap?.let { bitmap -> onImageLoaded?.invoke(bitmap) }
                    } ) }
            Box(Modifier.matchParentSize().drawBehind {
                val fade = 24.dp.toPx()
                drawRect(
                    brush = Brush.horizontalGradient( 0f to c.wall.copy(alpha = 0.85f), 1f to Color.Transparent, endX = fade ),
                    size = Size(fade, size.height) )
                drawRect(
                    brush = Brush.horizontalGradient( 0f to Color.Transparent, 1f to c.wall.copy(alpha = 0.85f) ),
                    topLeft = Offset(size.width - fade, 0f), size = Size(fade, size.height) ) }) }
        if (showHint) {
            Spacer(Modifier.height(9.dp))
            Text("长卷 · 左右拖动", color = c.muted, style = GalleryType.footnote) } } }
