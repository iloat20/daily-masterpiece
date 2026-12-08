package com.dailymasterpiece.app.ui.detail
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.db.Poem
import com.dailymasterpiece.app.widget.WidgetSchedule
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Fullscreen
import com.dailymasterpiece.app.domain.Discovery
import com.dailymasterpiece.app.ui.common.ArtworkViewer
import com.dailymasterpiece.app.ui.common.Wings
import com.dailymasterpiece.app.ui.common.DownloadButton
import com.dailymasterpiece.app.ui.common.EmptyState
import com.dailymasterpiece.app.ui.common.GalleryLightPool
import com.dailymasterpiece.app.ui.common.HANDSCROLL_ASPECT
import com.dailymasterpiece.app.ui.common.Hairline
import com.dailymasterpiece.app.ui.common.HandscrollStrip
import com.dailymasterpiece.app.ui.common.LocalGalleryWidth
import com.dailymasterpiece.app.ui.common.PaintingMount
import com.dailymasterpiece.app.ui.common.SourceBadge
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.common.institutionShortName
import com.dailymasterpiece.app.ui.common.pagePadding
import com.dailymasterpiece.app.ui.common.rememberGalleryWriteGate
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.vmFactory
/**
 * 详情页：画作 + 展签式元信息 + 动作。
 *
 * 元信息不再是「一块圆角卡片里六行键值」，改成展签的排法——标签与值之间靠字距和
 * 发丝线分栏，整体不填色块。桌面端把画作与展签左右并置；手机保持单列。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DetailScreen(
    id: Int,
    onOpenExplore: (source: String, query: String, category: String) -> Unit = { _, _, _ -> },
    isTodaySurface: Boolean = false,
    onImmersiveChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val container = (context.applicationContext as DailyApp).container
    val galleryGate = rememberGalleryWriteGate()
    val vm: DetailViewModel = viewModel(
        factory = vmFactory {
            DetailViewModel(
                container.paintingSource,
                container.poemSource,
                container.shareComposer,
                container.cardSaver,
                container.artworkRepository,
                container.favorites
            ) } )
    LaunchedEffect(id) { vm.load(id) }
    val s by vm.state.collectAsStateWithLifecycle()
    val c = LocalThemeColors.current
    val width = LocalGalleryWidth.current
    val p = s.painting
    val heartScale = remember { Animatable(1f) }
    // 长按/点按的初始值必须等画作真正加载后再取，否则「本来就已收藏」也会播一次心跳。
    val heartWasSaved = remember(p?.id) { mutableStateOf(s.saved) }
    val heartSpring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(s.saved) {
        if (heartWasSaved.value == s.saved) return@LaunchedEffect
        heartWasSaved.value = s.saved
        // 反馈克制：收藏只做一次很轻的呼吸（1.10 / 0.94），不做弹跳。
        if (s.saved) {
            heartScale.animateTo(1.10f, heartSpring)
        } else {
            heartScale.animateTo(0.94f, heartSpring) }
        heartScale.animateTo(1f, heartSpring) }
    LaunchedEffect(s.shareCard) {
        val file = s.shareCard
        val p = s.painting
        if (file != null && p != null) {
            val send = container.shareComposer.shareIntent(file, p, s.poem)
            val chooser = Intent.createChooser(send, "分享今日画作").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val outcome = dispatchShare {
                try { context.startActivity(chooser) }
                catch (e: ActivityNotFoundException) { throw NoShareTargetException() }
            }
            when (outcome) {
                ShareOutcome.LAUNCHED -> vm.onShareLaunched()
                ShareOutcome.NO_TARGET -> vm.onShareLaunchFailed(noTarget = true)
                ShareOutcome.FAILED -> vm.onShareLaunchFailed(noTarget = false) } } }
    var immersive by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = immersive) { immersive = false }
    // AppNav owns the tab bar, so the detail screen reports immersion instead
    // of trying to hide a bar it does not own. Report only real transitions:
    // a second DetailScreen may still be composed during a nav transition, and
    // an initial false from it must not cancel the active one.
    val currentOnImmersiveChange by rememberUpdatedState(onImmersiveChange)
    var immersiveReported by remember { mutableStateOf(false) }
    LaunchedEffect(immersive) {
        if (immersive == immersiveReported) return@LaunchedEffect
        immersiveReported = immersive
        currentOnImmersiveChange(immersive)
    }
    DisposableEffect(Unit) {
        onDispose { if (immersiveReported) currentOnImmersiveChange(false) }
    }
    val onImageLoaded = remember(p?.id, isTodaySurface) {
        if (!isTodaySurface || p == null) null
        else { bitmap: Bitmap -> WidgetSchedule.onTodayPaintingLoaded(context, p.id, bitmap) }
    }
    val storedAspect = p != null && p.imageWidth > 0 && p.imageHeight > 0
    var contentAspect by remember(p?.id) {
        mutableFloatStateOf(
            if (p == null) {
                4f / 3f
            } else if (storedAspect) {
                p.imageWidth.toFloat() / p.imageHeight
            } else {
                4f / 3f }
        ) }
    val handscroll = contentAspect >= HANDSCROLL_ASPECT
    Box(Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))) {
        if (p == null) {
            // 首帧还没读到作品时留一面空墙，不要先闪一行「未找到该作品」。
            if (s.loaded) {
                EmptyState("未找到该作品，请返回重试", modifier = Modifier.align(Alignment.Center)) }
            return@Box }
        if (immersive) {
            // 沉浸看画：只剩画和一面近黑的墙。画作按位图原始像素显示（1:1），
            // 不再 fit 到屏幕；超出部分用单指拖动查看，双指仍可缩放。
            Box(
                Modifier.fillMaxSize().background(c.shadow).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "退出沉浸看画"
                ) { immersive = false }
            ) {
                ArtworkViewer(
                    p.commonsUrl, contentDescription = p.title,
                    modifier = Modifier.fillMaxSize(), fill = true, nativeSize = true,
                    onAspect = { if (!storedAspect) contentAspect = it },
                    onTap = { immersive = false }, onImageLoaded = onImageLoaded )
                Text(
                    p.title, color = c.muted, style = GalleryType.footnote,
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp)
                )
            }
            return@Box
        }
        val wing = Wings.of(p.museum)
        val artistQuery = Discovery.artistQuery(p.artist, p.artistEn)
        val artwork = @Composable { modifier: Modifier ->
            Box(modifier) {
                if (handscroll) {
                    // 长卷不装框：一段纸带贴在墙上，能拖到哪儿就看到哪儿。
                    HandscrollStrip( url = p.commonsUrl, aspect = contentAspect, contentDescription = p.title,
                        height = if (width.isExpanded) 300.dp else 190.dp, onImageLoaded = onImageLoaded )
                } else {
                    GalleryLightPool(Modifier.matchParentSize())
                    PaintingMount( modifier = Modifier.fillMaxWidth(), contentAspect = contentAspect
                    ) {
                        ArtworkViewer( p.commonsUrl, contentDescription = p.title, modifier = Modifier.fillMaxSize(), fill = true,
                            onAspect = {
                                if (!storedAspect) contentAspect = it },
                            onImageLoaded = onImageLoaded
                        ) } } } }
        val label = @Composable { modifier: Modifier ->
            Column(modifier) {
                Text(p.title, color = c.ink, style = GalleryType.display)
                if (p.titleEn.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(p.titleEn, color = c.muted, style = GalleryType.original, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SourceBadge(institutionShortName(p.museum))
                    Spacer(Modifier.width(14.dp))
                    Text(
                        if (wing != null) "${p.category} ›" else p.category, color = c.accent, style = GalleryType.label,
                        modifier = if (wing != null) {
                            Modifier.clip(RoundedCornerShape(2.dp))
                                .clickable { onOpenExplore(wing.key, "", p.category) }.padding(2.dp)
                        } else {
                            Modifier }
                    ) }
                Spacer(Modifier.height(18.dp))
                Hairline()
                Spacer(Modifier.height(6.dp))
                MetaRow( "作者", p.artist,
                    onClick = if (wing != null && wing.searchable && artistQuery != null) {
                        { onOpenExplore(wing.key, artistQuery, "全部") }
                    } else {
                        null } )
                MetaRow("年代", p.year)
                MetaRow("材质", p.medium)
                if (p.size.isNotBlank()) MetaRow("尺寸", p.size)
                MetaRow( "馆藏", p.museum,
                    onClick = if (wing != null) {
                        { onOpenExplore(wing.key, "", "全部") }
                    } else {
                        null } )
                MetaRow("编号", if (p.accession.isNotEmpty()) p.accession else p.department)
                Spacer(Modifier.height(6.dp))
                Hairline()
                Spacer(Modifier.height(18.dp))
                Text(p.description, color = c.ink.copy(alpha = 0.86f), style = GalleryType.body)
                // 诗句从今日页搬到这里，落在下载与动作轨之上：先读完画，再读一句，再决定怎么处理它。
                val poem = s.poem
                if (poem != null && poem.line.isNotBlank()) {
                    Spacer(Modifier.height(26.dp))
                    Hairline()
                    Spacer(Modifier.height(16.dp))
                    Text("诗句", color = c.muted, style = GalleryType.label)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        poem.line, color = c.ink, fontSize = 16.sp, fontFamily = GoogleSans,
                        lineHeight = 27.sp, letterSpacing = 0.6.sp )
                    Spacer(Modifier.height(10.dp))
                    Text(poemCredit(poem), color = c.muted, style = GalleryType.fact)
                    // 配对说明：一句为什么是这幅画配这句诗，灰字排在出处之下，不做卡片。
                    if (poem.appreciation.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(poem.appreciation, color = c.muted, style = GalleryType.body, lineHeight = 22.sp)
                    } }
                Spacer(Modifier.height(26.dp))
                DownloadButton(
                    if (p.imageWidth > 0 && p.imageHeight > 0) "${p.imageWidth} × ${p.imageHeight}" else "",
                    s.progress, s.done,
                    modifier = Modifier.semantics { traversalIndex = 1f }
                ) { galleryGate { vm.download(p.id) } }
                Spacer(Modifier.height(16.dp))
                Hairline()
                ActionRail(
                    onImmersive = { immersive = true },
                    onShare = { vm.share(c) }, sharing = s.sharing,
                    onSaveCard = { galleryGate { vm.save(c) } }, savingCard = s.savingCard, cardSaved = s.cardSaved,
                    onToggleFavorite = { vm.toggleSaved() }, saved = s.saved, togglingFavorite = s.togglingSave,
                    heartScale = heartScale.value
                )
                val hint = when {
                    s.downloadFailed -> "下载失败，检查网络或相册权限后重试"
                    s.shareFailed -> "制卡失败，稍后再试"
                    s.shareNoTarget -> "没有可分享的应用"
                    s.shareLaunchFailed -> "分享失败，稍后再试"
                    s.saveCardFailed -> "保存失败，检查相册权限后重试"
                    else -> null }
                if (hint != null) {
                    Text( hint, color = c.muted, style = GalleryType.footnote, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    ) }
                Spacer(Modifier.height(28.dp))
            } }
        if (width.isExpanded) {
            Row(
                Modifier.align(Alignment.TopCenter).widthIn(max = 1180.dp).fillMaxSize()
                    .padding(horizontal = width.pagePadding, vertical = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(48.dp)
            ) {
                artwork(Modifier.weight(1.2f))
                label(Modifier.weight(1f).widthIn(max = 440.dp).verticalScroll(rememberScrollState()))
            }
        } else {
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 720.dp).fillMaxSize()
                    .verticalScroll(rememberScrollState()).padding(horizontal = width.pagePadding, vertical = 28.dp)
            ) {
                artwork(Modifier.fillMaxWidth())
                Spacer(Modifier.height(26.dp))
                label(Modifier.fillMaxWidth())
            } } } }
/**
 * 展签事实行：标签宽字距居左、值居右，中间不填色块，只靠间距分栏。
 * 可点击的行（作者、馆藏）用 accent 提示，仍是一行文字而不是按钮。
 */
@Composable
private fun MetaRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    val c = LocalThemeColors.current
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(2.dp)).clickable(onClick = onClick) else Modifier)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(label, color = c.muted, style = GalleryType.label, modifier = Modifier.width(72.dp))
        Text(
            if (onClick != null) "$value ›" else value,
            color = if (onClick != null) c.accent else c.ink,
            style = GalleryType.fact,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        ) } }
/**
 * 底部动作轨：四格等宽，格间一条发丝线，图标在上、动作名在下。
 *
 * 收藏从画框右上角挪到这里，成为整页最后一个动作——看完再决定是否留下。
 * 只有「已收藏」用 sealInk、「已保存」用 accent，其余一律 muted，不给按钮上底色。
 */
@Composable
private fun ActionRail(
    onImmersive: () -> Unit,
    onShare: () -> Unit, sharing: Boolean,
    onSaveCard: () -> Unit, savingCard: Boolean, cardSaved: Boolean,
    onToggleFavorite: () -> Unit, saved: Boolean, togglingFavorite: Boolean,
    heartScale: Float,
    modifier: Modifier = Modifier
) {
    val c = LocalThemeColors.current
    Row(modifier.fillMaxWidth().height(66.dp), verticalAlignment = Alignment.CenterVertically) {
        RailCell( Icons.Outlined.Fullscreen, "沉浸", c.muted, onImmersive,
            Modifier.weight(1f).semantics { traversalIndex = 2f } )
        RailDivider()
        RailCell( Icons.Outlined.Share, if (sharing) "制卡中" else "分享", c.muted, onShare,
            Modifier.weight(1f).semantics { traversalIndex = 3f }, enabled = !sharing )
        RailDivider()
        RailCell( Icons.Outlined.SaveAlt, when { savingCard -> "保存中"; cardSaved -> "已保存"; else -> "保存" },
            if (cardSaved) c.accent else c.muted, onSaveCard,
            Modifier.weight(1f).semantics { traversalIndex = 4f }, enabled = !savingCard )
        RailDivider()
        RailCell( if (saved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, if (saved) "已收藏" else "收藏",
            if (saved) c.sealInk else c.muted, onToggleFavorite,
            Modifier.weight(1f).semantics { traversalIndex = 5f }, enabled = !togglingFavorite, iconScale = heartScale ) }
}
@Composable
private fun RailCell( icon: ImageVector, label: String, tint: Color, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, iconScale: Float = 1f
) {
    Column( modifier.fillMaxHeight().clip(RoundedCornerShape(2.dp)).clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon( icon, contentDescription = null, tint = tint,
            modifier = Modifier.size(18.dp).graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale } )
        Spacer(Modifier.height(7.dp))
        Text(label, color = tint, style = GalleryType.action, maxLines = 1) }
}
@Composable
private fun RailDivider() {
    val c = LocalThemeColors.current
    Box(Modifier.width(1.dp).height(24.dp).background(c.hairline))
}
/** 诗句出处：缺字段时不留悬空的分隔符或书名号。 */
private fun poemCredit(poem: Poem): String {
    val who = listOf(poem.dynasty, poem.author).filter { it.isNotBlank() }.joinToString(" · ")
    val title = poem.title.takeIf { it.isNotBlank() }?.let { "《$it》" }.orEmpty()
    return who + title
}
