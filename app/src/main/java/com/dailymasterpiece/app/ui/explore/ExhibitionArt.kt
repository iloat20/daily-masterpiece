package com.dailymasterpiece.app.ui.explore
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.dailymasterpiece.app.ui.common.artworkContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import com.dailymasterpiece.app.data.repo.ArtCollection
import com.dailymasterpiece.app.domain.Museums
import com.dailymasterpiece.app.ui.common.CachedArtworkImage
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
@Composable
fun exhibitionWallBrush(dark: Color, light: Color): Brush =
    androidx.compose.runtime.remember(dark, light) {
        Brush.verticalGradient(listOf(light, dark)) }
fun exhibitionCredit(collection: ArtCollection): String {
    val credit = collection.credit.ifBlank { "OPEN ACCESS · CROSS-COLLECTION" }
    if (collection.works.all { Museums.isOpenAccess(it.id) }) return credit
    return when {
        credit.contains("开放馆藏") -> credit.replace("开放馆藏", "馆藏")
        credit.contains("OPEN ACCESS") -> credit.replace("OPEN ACCESS", "CROSS-COLLECTION")
        else -> credit } }
private val ROMAN = listOf( "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII" )
fun romanMonth(month: Int): String =
    ROMAN.getOrElse(((month - 1) % 12 + 12) % 12) { "I" }
fun exhibitionYears(collection: ArtCollection): String {
    val from = collection.yearFrom.takeIf { it in 1000..2100 }
    val to = collection.yearTo.takeIf { it in 1000..2100 }
    return when {
        from != null && to != null && from != to -> "$from — $to"
        from != null -> "$from"
        to != null -> "$to"
        else -> "年代未详" } }
@Composable
fun ExhibitionSeal(month: Int, modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    // 印章：降饱和的赭红，只做一枚小记号，不再抢展品的注意力。
    Box( modifier.size(32.dp).clip(RoundedCornerShape(2.dp)).background(c.seal.copy(alpha = 0.88f)), contentAlignment = Alignment.Center
    ) {
        Text( romanMonth(month), color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 13.sp), maxLines = 1, fontFamily = GoogleSans, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        ) } }
@Composable
fun ExhibitionWall( collection: ArtCollection, cache: ExhibitionImageCache, modifier: Modifier = Modifier, slots: Int = 3
) {
    val urls = ExhibitionImageCache.coverUrls(collection.works.map { it.imageUrl }, slots)
    if (urls.isEmpty()) return
    val variant = (collection.month - 1) % 3
    val weights = when (variant) {
        0 -> listOf(1.18f, 0.82f, 1.0f, 0.92f)
        1 -> listOf(0.86f, 1.22f, 0.94f, 1.0f)
        else -> listOf(1.0f, 0.78f, 1.16f, 0.9f) }
    val heights = when (variant) {
        0 -> listOf(0.96f, 0.74f, 0.88f, 0.70f)
        1 -> listOf(0.76f, 0.98f, 0.84f, 0.72f)
        else -> listOf(0.90f, 0.70f, 0.96f, 0.78f) }
    Row( modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        urls.take(slots).forEachIndexed { index, url ->
            FramedWork( url = url, cache = cache,
                weight = weights.getOrElse(index) { 1f },
                heightFraction = heights.getOrElse(index) { 0.85f }
            ) } } }
@Composable
private fun RowScope.FramedWork( url: String, cache: ExhibitionImageCache, weight: Float, heightFraction: Float
) {
    val c = LocalThemeColors.current
    Box( Modifier.weight(weight).fillMaxHeight(heightFraction).shadow(5.dp, RoundedCornerShape(2.dp), ambientColor = Color.Black, spotColor = Color.Black).clip(RoundedCornerShape(2.dp)).background(c.matBoard)
            .border(1.dp, c.frame, RoundedCornerShape(2.dp)).padding(4.dp)
    ) {
        CachedArtworkImage( url = url, contentDescription = null, contentScale = artworkContentScale(url), modifier = Modifier.fillMaxSize(), cache = cache
        ) } }
@Composable
fun ExhibitionDuo( collection: ArtCollection, cache: ExhibitionImageCache, modifier: Modifier = Modifier
) {
    val covers = ExhibitionImageCache.coverUrls(collection.works.map { it.imageUrl })
    val urls = if (covers.size >= 2) listOf(covers.first(), covers.last()) else covers
    if (urls.isEmpty()) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        urls.forEach { url ->
            val c = LocalThemeColors.current
            Box( Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(c.matBoard).border(1.dp, c.frame.copy(alpha = 0.8f), RoundedCornerShape(2.dp)).padding(2.dp)
            ) {
                CachedArtworkImage( url = url, contentDescription = null, contentScale = artworkContentScale(url), modifier = Modifier.fillMaxSize(), cache = cache
                ) } } } }
@Composable
fun ExhibitionLabel( collection: ArtCollection, modifier: Modifier = Modifier, titleSize: Int = 19, showNote: Boolean = true
) {
    val c = LocalThemeColors.current
    Column(modifier.fillMaxWidth()) {
        Text( collection.title, color = Color.White.copy(alpha = 0.94f), fontSize = titleSize.sp, fontFamily = GoogleSans, fontWeight = FontWeight.Medium, letterSpacing = 1.4.sp, maxLines = 1, overflow = TextOverflow.Ellipsis )
        if (collection.tagline.isNotBlank()) {
            Spacer(Modifier.height(5.dp))
            Text( collection.tagline, color = c.sealInk, fontSize = 10.sp, fontFamily = GoogleSans, fontStyle = FontStyle.Italic, letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            ) }
        if (showNote) {
            Spacer(Modifier.height(8.dp))
            Text( collection.note, color = Color.White.copy(alpha = 0.70f), fontSize = 10.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
            ) }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text( exhibitionCredit(collection), color = Color.White.copy(alpha = 0.55f), style = GalleryType.footnote, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f) )
            Spacer(Modifier.width(10.dp))
            Text(
                "${exhibitionYears(collection)} · ${collection.works.size} 件", color = Color.White.copy(alpha = 0.55f), style = GalleryType.footnote, maxLines = 1
            ) } } }
@Composable
fun exhibitionLabelBackdrop(): Brush {
    val c = LocalThemeColors.current
    return androidx.compose.runtime.remember(c.frame) {
        Brush.verticalGradient( listOf(c.frame.copy(alpha = 0.84f), c.frame.copy(alpha = 0.97f))
        ) } }
