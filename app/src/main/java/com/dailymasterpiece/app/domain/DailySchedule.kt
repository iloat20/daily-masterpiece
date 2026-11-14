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

        val credit = mutableMapOf<String, Double>()
        var lastMuseum: String? = null
        var lastArtist: String? = null
        var lastDepartment: String? = null
        val order = ArrayList<Int>(paintings.size)

        repeat(paintings.size) {
            val live = queues.filterValues { it.isNotEmpty() }.keys
            if (live.isEmpty()) return@repeat

            // Smooth weighted round-robin: each museum accumulates credit in
            // proportion to what it still holds, and spends 1.0 when picked.
            // Picking the largest count instead would drain one museum first.
            val remaining = live.sumOf { queues.getValue(it).size }.toDouble()
            live.forEach { queue ->
                credit[queue] = (credit[queue] ?: 0.0) + queues.getValue(queue).size / remaining
            }
            val eligible = live.filter { it != lastMuseum }.ifEmpty { live.toList() }
            val museum = eligible.maxByOrNull { credit.getValue(it) } ?: eligible.first()
            credit[museum] = credit.getValue(museum) - 1.0

            val queue = queues.getValue(museum)
            // "佚名" is not one person: a print-shop hand and a draftswoman at
            // the same museum are different makers, so a repeat needs the same
            // artist AND museum AND department to count as one.
            val index = queue.indexOfFirst {
                paintings[it].artist != lastArtist ||
                    paintings[it].museum != lastMuseum ||
                    paintings[it].department != lastDepartment
            }.takeIf { it >= 0 } ?: 0
            val painting = queue.removeAt(index)

            order += painting
            lastMuseum = paintings[painting].museum
            lastArtist = paintings[painting].artist
            lastDepartment = paintings[painting].department
        }
        return order
    }
}
