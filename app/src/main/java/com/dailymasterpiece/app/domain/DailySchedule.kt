package com.dailymasterpiece.app.domain

import com.dailymasterpiece.app.data.db.Painting
import kotlin.random.Random

/**
 * Decides the order in which the 365 paintings are shown.
 *
 * The dataset arrives grouped by source, so serving it in id order means 140
 * straight days of Cleveland, and 16 days of the same artist in a row. This
 * rebuilds the running order with two rules:
 *
 *  1. museums alternate — every day should come from a different institution
 *     than the day before, in proportion to how many works each one lent;
 *  2. no two consecutive days share an artist.
 *
 * Both are only possible because no single artist holds more than half the
 * dataset (the largest is 佚名 with 35 of 365). When they cannot be satisfied —
 * a tiny custom dataset, or the last few items of one museum — the algorithm
 * degrades to "least bad" instead of dropping works.
 *
 * The result is a pure function of the list, so the same day always yields the
 * same painting, on every device and after every restart.
 */
object DailySchedule {

    /** Fixed seed: the running order must not change between launches. */
    private const val SEED = 20_261_114L

    /**
     * Returns painting indices in viewing order. The list is a permutation of
     * `0 until paintings.size`; the caller maps `epochDay % size` onto it.
     */
    fun order(paintings: List<Painting>): List<Int> {
        if (paintings.size <= 1) return paintings.indices.toList()

        val random = Random(SEED)
        // Sorted by museum so the shuffle below consumes the RNG in a fixed order.
        val queues = paintings.indices
            .groupBy { paintings[it].museum }
            .toSortedMap()
            .mapValues { (_, ids) -> ids.shuffled(random).toMutableList() }

        val n = paintings.size
        // Every hall is due at a fixed interval of n/size days: its works land
        // in n/size-sized steps across the whole year. Weight *by count* cannot
        // work here — the curated set gives the National Gallery 210 of 365
        // works, so a count-driven picker keeps choosing the biggest hall and
        // then has to spend the remainder in one block (55 days in a row). A
        // fixed interval never lets a hall fall behind.
        val step = queues.mapValues { n * 1000L / it.value.size }
        val dueAt = mutableMapOf<String, Long>()
        queues.forEach { (museum, ids) -> dueAt[museum] = step.getValue(museum) / 2 }
        var last: Painting? = null
        // How many days in a row the running order has come from one hall.
        var runMuseum: String? = null
        var runLength = 0
        val order = ArrayList<Int>(n)

        // "佚名" is not one person: a print-shop hand and a draftswoman in the
        // same museum are different makers, so those two only clash when the
        // museum and department match as well. Every named artist clashes on
        // the name alone, even across museums — Vincent van Gogh at the Met and
        // at Washington are still the same man two days in a row.
        fun clashes(candidate: Painting, previous: Painting?): Boolean {
            if (previous == null || candidate.artist != previous.artist) return false
            if (!ANONYMOUS.contains(candidate.artist)) return true
            return candidate.museum == previous.museum && candidate.department == previous.department
        }

        repeat(n) {
            val live = queues.filterValues { it.isNotEmpty() }.keys
            if (live.isEmpty()) return@repeat

            // Whoever is due first goes next. Ties break on the museum name so
            // the order is reproducible.
            val byDue = live.sortedWith(compareBy({ dueAt.getValue(it) }, { it }))
            // If the due hall can only offer yesterday's painter, the next one
            // in line is tried before the clash is accepted.
            val servable = byDue.filter { museum ->
                queues.getValue(museum).any { !clashes(paintings[it], last) }
            }
            val first = servable.firstOrNull() ?: byDue.first()
            // Another hall almost as due: let it go first and the repeated
            // day is avoided without anyone falling behind. Only when nothing
            // else is close does the same hall legitimately take two days.
            val alternative = servable.firstOrNull { it != runMuseum }
            val chosen = when {
                first != runMuseum -> first
                runLength >= 2 -> alternative ?: first
                alternative != null &&
                    dueAt.getValue(alternative) - dueAt.getValue(first) <= step.getValue(first) / 2 -> alternative
                else -> first
            }
            dueAt[chosen] = dueAt.getValue(chosen) + step.getValue(chosen)

            if (chosen == runMuseum) runLength++ else {
                runMuseum = chosen
                runLength = 1
            }

            val queue = queues.getValue(chosen)
            val index = queue.indexOfFirst { !clashes(paintings[it], last) }.takeIf { it >= 0 } ?: 0
            val painting = queue.removeAt(index)

            order += painting
            last = paintings[painting]
        }
        return order
    }

    private val ANONYMOUS = setOf("佚名", "Unknown", "unknown", "Anonyme")
}
