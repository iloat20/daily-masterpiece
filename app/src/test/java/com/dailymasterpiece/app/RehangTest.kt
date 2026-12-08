package com.dailymasterpiece.app
import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.domain.DailySchedule
import com.dailymasterpiece.app.domain.Rehang
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
/**
 * The app re-hangs the year itself from 2027 on. These pin the three promises
 * that make that safe: the picture stays in its season, the fixed dates keep
 * their work, and the pacing survives the move.
 */
class RehangTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val real: List<Painting> = json.decodeFromString(
        ListSerializer(Painting.serializer()),
        File("src/main/assets/seed_paintings.json").readText()
    )
    private fun order(year: Int) = DailySchedule.order(real, year)
    @Test
    fun theBaseYearIsThePrintedCalendar() {
        assertEquals(real.indices.toList(), order(2026))
    }
    @Test
    fun aLaterYearIsStillTheSameYearOfPictures() {
        val hung = order(2030)
        assertEquals(real.size, hung.size)
        assertEquals(real.indices.toList(), hung.sorted())
    }
    @Test
    fun everyPictureStaysInItsOwnSeason() {
        val hung = order(2030)
        val moved = hung.indices.filter { hung[it] != it }
        assertTrue("the re-hang must actually move pictures", moved.size > real.size / 2)
        moved.forEach { slot ->
            assertEquals(
                "slot $slot left its season",
                Rehang.seasonAt(slot), Rehang.seasonAt(hung[slot])
            )
        }
    }
    @Test
    fun noDateCarriesTheSamePictureTwoYearsRunning() {
        val hung = order(2027)
        val repeated = real.indices.filter { !Rehang.isAnchor(it) && hung[it] == it }
        assertEquals("dates outside the fixed ones must all change: $repeated", emptyList<Int>(), repeated)
    }
    @Test
    fun fixedDatesKeepTheWorkWrittenForThem() {
        val base = order(2026)
        listOf(2030, 2035, 2040).forEach { year ->
            val hung = order(year)
            (base.indices).filter { Rehang.isAnchor(it) }.forEach { slot ->
                assertEquals("anchor $slot moved in $year", base[slot], hung[slot])
            }
        }
    }
    @Test
    fun noTwoConsecutiveDaysShareAPainter() {
        val pairs = order(2030).zipWithNext()
            .filter { (a, b) -> real[a].artist == real[b].artist }
            .map { (a, b) -> "${real[a].artist} (#${real[a].id}, #${real[b].id})" }
        assertTrue("consecutive works by the same artist: $pairs", pairs.isEmpty())
    }
    @Test
    fun twoYearsAreTwoDifferentHangs() {
        val a = order(2030)
        val b = order(2031)
        assertTrue("consecutive years must not repeat the same arrangement", a != b)
    }
}
