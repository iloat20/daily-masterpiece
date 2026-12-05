package com.dailymasterpiece.app.ui.theme
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.dailymasterpiece.app.R
private fun googleSans(weight: Int, italic: Boolean = false): Font = Font( resId = R.font.google_sans_flex, weight = FontWeight(weight), style = if (italic) FontStyle.Italic else FontStyle.Normal,
    variationSettings = FontVariation.Settings( FontVariation.weight(weight), FontVariation.slant(if (italic) -10f else 0f) ) )
val GoogleSans: FontFamily = FontFamily( googleSans(300), googleSans(400), googleSans(500), googleSans(600), googleSans(700), googleSans(800), googleSans(400, italic = true), googleSans(600, italic = true) )
object GoogleSansTypefaces {
    fun regular(context: Context): Typeface = ResourcesCompat.getFont(context, R.font.google_sans_flex) ?: Typeface.SANS_SERIF
    fun bold(context: Context): Typeface {
        val base = regular(context)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(base, 700, false)
        } else {
            Typeface.create(base, Typeface.BOLD) } } }
val AppTypography: Typography = Typography().let { base ->
    Typography( displayLarge = base.displayLarge.copy(fontFamily = GoogleSans), displayMedium = base.displayMedium.copy(fontFamily = GoogleSans), displaySmall = base.displaySmall.copy(fontFamily = GoogleSans),
        headlineLarge = base.headlineLarge.copy(fontFamily = GoogleSans), headlineMedium = base.headlineMedium.copy(fontFamily = GoogleSans), headlineSmall = base.headlineSmall.copy(fontFamily = GoogleSans),
        titleLarge = base.titleLarge.copy(fontFamily = GoogleSans), titleMedium = base.titleMedium.copy(fontFamily = GoogleSans), titleSmall = base.titleSmall.copy(fontFamily = GoogleSans),
        bodyLarge = base.bodyLarge.copy(fontFamily = GoogleSans), bodyMedium = base.bodyMedium.copy(fontFamily = GoogleSans), bodySmall = base.bodySmall.copy(fontFamily = GoogleSans),
        labelLarge = base.labelLarge.copy(fontFamily = GoogleSans), labelMedium = base.labelMedium.copy(fontFamily = GoogleSans), labelSmall = base.labelSmall.copy(fontFamily = GoogleSans)
    ) }
/**
 * 展陈式排版层级。
 *
 * 博物馆展签的读法是「作者 → 题名 → 原文题名 → 材质尺寸 → 说明 → 编号」，层级靠
 * **字号、字重与字距**拉开，不靠色块和粗体。这里的每一条都对应展签上的一行：
 * 新 UI 优先从这里取样式，不要再散写 `fontSize = x.sp`。
 *
 * 字重整体偏轻（Regular / Medium），Bold 只留给印章与数字；说明文字行高放宽到 1.6 倍，
 * 让眼睛在墙上「停得住」。
 */
object GalleryType {
    /** 展品主标题（详情页题名）。 */
    val display = TextStyle(fontFamily = GoogleSans, fontSize = 25.sp, lineHeight = 33.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
    /** 展签题名（今日页墙签）。 */
    val title = TextStyle(fontFamily = GoogleSans, fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp)
    /** 列表题名（时间线、特展卡）。 */
    val item = TextStyle(fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)
    /** 作者名：展签第一行，字距略宽，像印上去的。 */
    val artist = TextStyle(fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, letterSpacing = 1.2.sp)
    /** 原文题名：斜体，退到题名之下。 */
    val original = TextStyle(fontFamily = GoogleSans, fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, fontStyle = FontStyle.Italic, letterSpacing = 0.2.sp)
    /** 展签正文（作品说明）：行高放宽，段间留白由布局给。 */
    val body = TextStyle(fontFamily = GoogleSans, fontSize = 12.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.2.sp)
    /** 材质 / 尺寸 / 年代这类事实行。 */
    val fact = TextStyle(fontFamily = GoogleSans, fontSize = 10.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.5.sp)
    /** 小标签：分类、馆名、编号，全大写感来自宽字距。 */
    val label = TextStyle(fontFamily = GoogleSans, fontSize = 9.sp, lineHeight = 13.sp, fontWeight = FontWeight.Normal, letterSpacing = 1.8.sp)
    /** 展签脚注（编号、来源）。 */
    val footnote = TextStyle(fontFamily = GoogleSans, fontSize = 9.sp, lineHeight = 13.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.8.sp)
    /** 动作文字（详情、保存、返回）：不加粗，像展签末尾的一行指引。 */
    val action = TextStyle(fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 1.sp)
    /** 章节小标题：宽字距的中性灰小字，不抢展品。 */
    val section = TextStyle(fontFamily = GoogleSans, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 2.4.sp)
    /** 数字读数（件数、缓存大小）。 */
    val numeral = TextStyle(fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp)
}
