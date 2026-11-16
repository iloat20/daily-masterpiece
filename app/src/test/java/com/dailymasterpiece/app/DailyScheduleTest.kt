package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.domain.DailySchedule
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Content variety is a property of the whole running order, not of a single
 * pick, so it is checked on the real 365-day dataset rather than on a fixture.
 */
class DailyScheduleTest {

    private fun painting(id: Int, artist: String, museum: String) = Painting(
        id = id, title = "t$id", titleEn = "t$id", artist = artist, artistEn = artist,
        year = "1900", medium = "oil", size = "", museum = museum, department = "",
        accession = "", category = "油画", description = "", commonsUrl = "https://x/$id",
        imageWidth = 1000, imageHeight = 1000, imageBytes = 0
    )

    private val json = Json { ignoreUnknownKeys = true }

    private val real: List<Painting> = json
        .decodeFromString(
            ListSerializer(Painting.serializer()),
            File("src/main/assets/seed_paintings.json").readText()
        )

    @Test
    fun orderIsAPermutationOfTheDataset() {
        val order = DailySchedule.order(real)
        assertEquals(real.size, order.size)
        assertEquals(real.indices.toList(), order.sorted())
    }

    @Test
    fun theSameDayAlwaysYieldsTheSamePainting() {
        assertEquals(DailySchedule.order(real), DailySchedule.order(real))
    }

    @Test
    fun noTwoConsecutiveDaysShareAnArtist() {
        val order = DailySchedule.order(real)
        val repeats = order.zipWithNext()
            .filter { (a, b) -> real[a].artist == real[b].artist }
            .map { (a, b) -> "${real[a].artist} (#${real[a].id}, #${real[b].id})" }
        assertTrue("consecutive works by the same artist: $repeats", repeats.isEmpty())
    }

    @Test
    fun museumsAlternateInsteadOfArrivingInBlocks() {
        val order = DailySchedule.order(real)
        val museums = order.map { real[it].museum }
        val runs = museums.zipWithNext().count { (a, b) -> a == b }
        var streak = 1
        var maxStreak = 1
        for (i in 1 until museums.size) {
            streak = if (museums[i] == museums[i - 1]) streak + 1 else 1
            maxStreak = maxOf(maxStreak, streak)
        }
        val counts = museums.groupingBy { it }.eachCount()
        // No hall may arrive in a block: two days at most, and only where the
        // numbers force it (the National Gallery holds 210 of 365 works).
        assertNoBlock(museums, maxStreak, counts)
        // Repeats cannot be zero: 210 works from one hall across 365 days means
        // at least 210 - 155 = 55 same-hall neighbours. Per-hall pacing lands a
        // little above that floor by occasionally letting a small hall take two
        // days; a quarter of the year is the ceiling that would mean blocks are
        // creeping back.
        assertTrue(
            "same museum on consecutive days $runs times (floor 55, ceiling ${real.size / 4})",
            runs <= real.size / 4
        )
    }

    private fun assertNoBlock(museums: List<String>, maxStreak: Int, counts: Map<String, Int>) {
        assertTrue("longest block of one museum $maxStreak (counts=$counts)", maxStreak <= 2)
    }

    @Test
    fun everyMuseumStillGetsItsShare() {
        val order = DailySchedule.order(real)
        val shown = order.map { real[it].museum }.groupingBy { it }.eachCount()
        val expected = real.groupingBy { it.museum }.eachCount()
        assertEquals(expected, shown)
    }

    @Test
    fun singleWorkAndEmptyDatasetsAreHandled() {
        assertEquals(emptyList<Int>(), DailySchedule.order(emptyList()))
        assertEquals(listOf(0), DailySchedule.order(listOf(painting(0, "a", "m"))))
    }

    @Test
    fun aDominantArtistCannotBreakThePermutation() {
        // 5 of 9 works by one hand: adjacency is unavoidable, but nothing may be
        // dropped or duplicated when the rule cannot be satisfied.
        val list = (0 until 9).map { painting(it, if (it < 5) "same" else "other$it", "m$it") }
        val order = DailySchedule.order(list)
        assertEquals(list.indices.toList(), order.sorted())
    }
}
