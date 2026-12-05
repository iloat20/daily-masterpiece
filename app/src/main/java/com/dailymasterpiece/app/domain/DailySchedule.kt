package com.dailymasterpiece.app.domain
import com.dailymasterpiece.app.data.db.Painting
import kotlin.random.Random
object DailySchedule {
    private const val SEED = 20_261_114L
    fun order(paintings: List<Painting>): List<Int> {
        if (paintings.size <= 1) return paintings.indices.toList()
        val random = Random(SEED)
        val queues = paintings.indices
            .groupBy { paintings[it].museum }.toSortedMap()
            .mapValues { (_, ids) -> ids.shuffled(random).toMutableList() }
        val n = paintings.size
        val step = queues.mapValues { n * 1000L / it.value.size }
        val dueAt = mutableMapOf<String, Long>()
        queues.forEach { (museum, ids) -> dueAt[museum] = step.getValue(museum) / 2 }
        var last: Painting? = null
        var runMuseum: String? = null
        var runLength = 0
        val order = ArrayList<Int>(n)
        fun clashes(candidate: Painting, previous: Painting?): Boolean {
            if (previous == null || candidate.artist != previous.artist) return false
            if (!ANONYMOUS.contains(candidate.artist)) return true
            return candidate.museum == previous.museum && candidate.department == previous.department }
        repeat(n) {
            val live = queues.filterValues { it.isNotEmpty() }.keys
            if (live.isEmpty()) return@repeat
            val byDue = live.sortedWith(compareBy({ dueAt.getValue(it) }, { it }))
            val servable = byDue.filter { museum ->
                queues.getValue(museum).any { !clashes(paintings[it], last) } }
            val first = servable.firstOrNull() ?: byDue.first()
            val alternative = servable.firstOrNull { it != runMuseum }
            val chosen = when {
                first != runMuseum -> first
                runLength >= 2 -> alternative ?: first
                alternative != null &&
                    dueAt.getValue(alternative) - dueAt.getValue(first) <= step.getValue(first) / 2 -> alternative
                else -> first }
            dueAt[chosen] = dueAt.getValue(chosen) + step.getValue(chosen)
            if (chosen == runMuseum) runLength++ else {
                runMuseum = chosen
                runLength = 1 }
            val queue = queues.getValue(chosen)
            val index = queue.indexOfFirst { !clashes(paintings[it], last) }.takeIf { it >= 0 } ?: 0
            val painting = queue.removeAt(index)
            order += painting
            last = paintings[painting] }
        return order }
    private val ANONYMOUS = setOf("佚名", "Unknown", "unknown", "Anonyme") }
