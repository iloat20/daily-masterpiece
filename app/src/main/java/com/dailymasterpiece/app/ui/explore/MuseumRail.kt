package com.dailymasterpiece.app.ui.explore

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailymasterpiece.app.R
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.Wing
import com.dailymasterpiece.app.ui.common.Wings
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

/**
 * One museum's door on the Explore page.
 *
 * The old entry was a text chip: a reader had to tap it and wait for the
 * museum's grid before seeing any art. Each door now carries a 360px JPEG
 * bundled in the APK, so the entry paints on a cold install and in airplane
 * mode, and tapping it switches the wing under a picture that was already
 * visible. The artist line is the work's credit, not a second title.
 */
internal data class MuseumDoor(
    val wing: Wing,
    val cover: Int,
    val artist: String,
    /** Catalogued works with an image, used only to gate the door. */
    val works: Int
)

/**
 * Ten doors, in the same order as [Wings.all]. Assets are built by
 * `scripts/build_museum_doors.py`; this registry is the only place that maps a
 * source key to a drawable, so adding a wing without a door fails a test rather
 * than silently falling back to another museum's picture.
 *
 * [visible] applies a content floor: a museum that cannot fill a hall is not
 * shown as an entrance. Nationalmuseum's local index is the only one below
 * [MIN_WORKS]; the other nine clear it comfortably.
 */
internal object MuseumDoors {
    /**
     * A door must stand for at least this many catalogued works. Counts below
     * are the source's catalogue/search size on 2026-12-01, not how many are
     * on screen at once (browse samples 24). Nationalmuseum is a shipped local
     * index of 187 public-domain oils — the only museum under the floor.
     */
    const val MIN_WORKS = 500

    private val inventories = mapOf(
        ExploreRepository.SOURCE_CLEVELAND to 3_964,
        ExploreRepository.SOURCE_VA to 113_691,
        ExploreRepository.SOURCE_RIJKS to 5_338,
        ExploreRepository.SOURCE_GETTY to 6_600,
        ExploreRepository.SOURCE_MET to 61_322,
        ExploreRepository.SOURCE_TRETYAKOV to 1_763,
        ExploreRepository.SOURCE_DPM to 13_844,
        ExploreRepository.SOURCE_NGA to 2_916,
        ExploreRepository.SOURCE_NATIONALMUSEUM to 187,
        ExploreRepository.SOURCE_MIA to 3_018
    )

    private val covers = mapOf(
        ExploreRepository.SOURCE_CLEVELAND to R.drawable.museum_cleveland,
        ExploreRepository.SOURCE_VA to R.drawable.museum_va,
        ExploreRepository.SOURCE_RIJKS to R.drawable.museum_rijks,
        ExploreRepository.SOURCE_GETTY to R.drawable.museum_getty,
        ExploreRepository.SOURCE_MET to R.drawable.museum_met,
        ExploreRepository.SOURCE_TRETYAKOV to R.drawable.museum_tretyakov,
        ExploreRepository.SOURCE_DPM to R.drawable.museum_dpm,
        ExploreRepository.SOURCE_NGA to R.drawable.museum_nga,
        ExploreRepository.SOURCE_NATIONALMUSEUM to R.drawable.museum_nationalmuseum,
        ExploreRepository.SOURCE_MIA to R.drawable.museum_mia
    )

    private val artists = mapOf(
        ExploreRepository.SOURCE_CLEVELAND to "Lucas Cranach the Elder",
        ExploreRepository.SOURCE_VA to "Utagawa Hiroshige",
        ExploreRepository.SOURCE_RIJKS to "Johannes Vermeer",
        ExploreRepository.SOURCE_GETTY to "Vincent van Gogh",
        ExploreRepository.SOURCE_MET to "Katsushika Hokusai",
        ExploreRepository.SOURCE_TRETYAKOV to "Ivan Shishkin",
        ExploreRepository.SOURCE_DPM to "郎世宁",
        ExploreRepository.SOURCE_NGA to "Duccio di Buoninsegna",
        ExploreRepository.SOURCE_NATIONALMUSEUM to "Johan Christian Dahl",
        ExploreRepository.SOURCE_MIA to "Armand Guillaumin"
    )

    val all: List<MuseumDoor> by lazy {
        Wings.all.mapNotNull { wing ->
            val cover = covers[wing.key] ?: return@mapNotNull null
            val artist = artists[wing.key] ?: return@mapNotNull null
            val works = inventories[wing.key] ?: return@mapNotNull null
            MuseumDoor(wing, cover, artist, works)
        }
    }

    val visible: List<MuseumDoor> by lazy {
        all.filter { it.works >= MIN_WORKS }
    }
}

/**
 * A horizontal catalogue of museum doors. This is deliberately not another
 * chip row: the picture is the entry, the label is the wall card, and the
 * selected door gets the ink plaque plus a vermilion seal dot so the current
 * wing is readable at a glance. It scrolls to the selected source when a
 * detail-page link opens a wing that is off-screen.
 *
 * The row only receives [MuseumDoors.visible]: a thin catalogue keeps
 * working for search and deep links, but does not get a door of its own.
 */
@Composable
internal fun MuseumRail(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalThemeColors.current
    val doors = remember { MuseumDoors.visible }
    val listState = rememberLazyListState()

    LaunchedEffect(selected, doors) {
        val index = doors.indexOfFirst { it.wing.key == selected }
        if (index >= 0) listState.animateScrollToItem(index)
    }

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 1.dp, end = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "博物馆",
                color = c.ink,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.8.sp,
                fontFamily = GoogleSans
            )
            Spacer(Modifier.weight(1f))
            Text(
                "${doors.size} 家馆藏 · 左右滑动",
                color = c.muted,
                fontSize = 8.sp,
                letterSpacing = 0.6.sp,
                fontFamily = GoogleSans
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth().height(126.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(doors, key = { it.wing.key }) { door ->
                MuseumDoorCard(
                    door = door,
                    selected = door.wing.key == selected,
                    onClick = { onSelect(door.wing.key) }
                )
            }
        }
    }
}

@Composable
private fun MuseumDoorCard(
    door: MuseumDoor,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = LocalThemeColors.current
    val shape = RoundedCornerShape(4.dp)
    Column(
        Modifier
            .width(124.dp)
            .fillMaxHeight()
            .clip(shape)
            .background(c.frame)
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick
            )
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(4.dp)
                .background(c.matBoard)
                .border(1.dp, c.frame.copy(alpha = 0.55f))
                .padding(3.dp)
        ) {
            Image(
                painter = painterResource(door.cover),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(if (selected) c.ink else c.surface)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected) {
                    Box(
                        Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(c.seal)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    door.wing.name,
                    color = if (selected) c.wall else c.ink,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    fontFamily = GoogleSans,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                door.artist,
                color = if (selected) c.wall.copy(alpha = 0.72f) else c.muted,
                fontSize = 8.sp,
                fontFamily = GoogleSans,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

