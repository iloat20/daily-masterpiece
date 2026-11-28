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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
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
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

/** The wall behind a hang: warm at the top, deepening toward the label rail. */
@Composable
fun exhibitionWallBrush(dark: Color, light: Color): Brush =
    androidx.compose.runtime.remember(dark, light) {
        Brush.verticalGradient(listOf(light, dark))
    }

/**
 * Thematic shows borrow across collections, so the wall label carries a
 * data-driven credit ("14 位名家 · 3 家开放馆藏") instead of a single museum's
 * name. Old assets without a credit still read as a plain open-access hang.
 *
 * A show that borrows 故宫 or Tretyakov works must not call itself "开放馆藏":
 * those images are museum copyright, not open data (NOTICE.md). Keep the
 * phrase only when every work in the room really is openly licensed.
 */
fun exhibitionCredit(collection: ArtCollection): String {
    val credit = collection.credit.ifBlank { "OPEN ACCESS · CROSS-COLLECTION" }
    if (collection.works.all { Museums.isOpenAccess(it.id) }) return credit
    return when {
        credit.contains("开放馆藏") -> credit.replace("开放馆藏", "馆藏")
        credit.contains("OPEN ACCESS") -> credit.replace("OPEN ACCESS", "CROSS-COLLECTION")
        else -> credit
    }
}

/** Roman month numerals read as a museum's catalogue numbers. */
private val ROMAN = listOf(
    "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"
)

fun romanMonth(month: Int): String =
    ROMAN.getOrElse(((month - 1) % 12 + 12) % 12) { "I" }

/** A readable date span; 9999 and two-digit parses mean "undated". */
fun exhibitionYears(collection: ArtCollection): String {
    val from = collection.yearFrom.takeIf { it in 1000..2100 }
    val to = collection.yearTo.takeIf { it in 1000..2100 }
    return when {
        from != null && to != null && from != to -> "$from — $to"
        from != null -> "$from"
        to != null -> "$to"
        else -> "年代未详"
    }
}

/** The vermilion seal: a catalogue number, not a decorative gold line. */
@Composable
fun ExhibitionSeal(month: Int, modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Box(
        modifier.size(34.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(c.seal.copy(alpha = 0.92f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center
    ) {
        // One line, auto-sized. The stamp used to stack "XI" over "月展" at
        // fixed sizes; at a raised system font scale that column overflowed the
        // 34dp square and the month read as a clipped smudge. Roman numerals run
        // from I to XII, so the width has to give, not the box.
        Text(
            romanMonth(month),
            color = Color.White,
            fontSize = 13.sp,
            autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 14.sp),
            maxLines = 1,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        )
    }
}

/**
 * Three (or four) works hung at different heights and widths — a salon hang,
 * not a single cropped cover. The composition rotates by month so each of the
 * twelve shows has its own silhouette on the wall.
 */
@Composable
fun ExhibitionWall(
    collection: ArtCollection,
    cache: ExhibitionImageCache,
    modifier: Modifier = Modifier,
    slots: Int = 3
) {
    val urls = ExhibitionImageCache.coverUrls(collection.works.map { it.imageUrl }, slots)
    if (urls.isEmpty()) return
    val variant = (collection.month - 1) % 3
    val weights = when (variant) {
        0 -> listOf(1.18f, 0.82f, 1.0f, 0.92f)
        1 -> listOf(0.86f, 1.22f, 0.94f, 1.0f)
        else -> listOf(1.0f, 0.78f, 1.16f, 0.9f)
    }
    val heights = when (variant) {
        0 -> listOf(0.96f, 0.74f, 0.88f, 0.70f)
        1 -> listOf(0.76f, 0.98f, 0.84f, 0.72f)
        else -> listOf(0.90f, 0.70f, 0.96f, 0.78f)
    }
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        urls.take(slots).forEachIndexed { index, url ->
            FramedWork(
                url = url,
                cache = cache,
                weight = weights.getOrElse(index) { 1f },
                heightFraction = heights.getOrElse(index) { 0.85f }
            )
        }
    }
}

/** A passe-partout around one painting: mat board, then the picture. */
@Composable
private fun RowScope.FramedWork(
    url: String,
    cache: ExhibitionImageCache,
    weight: Float,
    heightFraction: Float
) {
    val c = LocalThemeColors.current
    Box(
        Modifier.weight(weight).fillMaxHeight(heightFraction)
            .shadow(5.dp, RoundedCornerShape(2.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(2.dp))
            .background(c.matBoard)
            .border(1.dp, c.frame, RoundedCornerShape(2.dp))
            .padding(4.dp)
    ) {
        CachedArtworkImage(
            url = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            cache = cache
        )
    }
}

/** Two small pictures side by side, for the browsable strip cards. */
@Composable
fun ExhibitionDuo(
    collection: ArtCollection,
    cache: ExhibitionImageCache,
    modifier: Modifier = Modifier
) {
    // Use the same four-cover spread the warm-up downloads, then take the
    // earliest and the latest: both are guaranteed to be on disk already.
    val covers = ExhibitionImageCache.coverUrls(collection.works.map { it.imageUrl })
    val urls = if (covers.size >= 2) listOf(covers.first(), covers.last()) else covers
    if (urls.isEmpty()) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        urls.forEach { url ->
            val c = LocalThemeColors.current
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(c.matBoard)
                    .border(1.dp, c.frame.copy(alpha = 0.8f), RoundedCornerShape(2.dp))
                    .padding(2.dp)
            ) {
                CachedArtworkImage(
                    url = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    cache = cache
                )
            }
        }
    }
}

/** The wall label: title, curatorial line, credit and count. */
@Composable
fun ExhibitionLabel(
    collection: ArtCollection,
    modifier: Modifier = Modifier,
    titleSize: Int = 19,
    showNote: Boolean = true
) {
    val c = LocalThemeColors.current
    Column(modifier.fillMaxWidth()) {
        Text(
            collection.title, color = Color.White, fontSize = titleSize.sp,
            fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (collection.tagline.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                collection.tagline, color = c.seal.copy(alpha = 0.95f), fontSize = 10.sp,
                fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
                letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (showNote) {
            Spacer(Modifier.height(5.dp))
            Text(
                collection.note, color = Color.White.copy(alpha = 0.76f),
                fontSize = 9.5.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                exhibitionCredit(collection), color = Color.White.copy(alpha = 0.52f),
                fontSize = 7.5.sp, letterSpacing = 0.8.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "${exhibitionYears(collection)} · ${collection.works.size} 件",
                color = Color.White.copy(alpha = 0.6f), fontSize = 8.sp, maxLines = 1
            )
        }
    }
}

/**
 * A dark panel under the pictures; text sits on the wall, not on the art.
 * Always built from the frame tone (dark in all three themes) — using the
 * wall colour would turn white type into white-on-cream in Archive.
 */
@Composable
fun exhibitionLabelBackdrop(): Brush {
    val c = LocalThemeColors.current
    return androidx.compose.runtime.remember(c.frame) {
        Brush.verticalGradient(
            listOf(c.frame.copy(alpha = 0.84f), c.frame.copy(alpha = 0.97f))
        )
    }
}
