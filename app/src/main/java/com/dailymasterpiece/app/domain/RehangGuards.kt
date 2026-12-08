package com.dailymasterpiece.app.domain

/**
 * Postconditions for the annual re-hang, checked at runtime rather than trusted
 * to the shuffle. The exhaustive test proves the algorithm meets them today; the
 * guard proves it still does on the phone, where a shuffled list is consumed by
 * the calendar without anyone looking at it.
 *
 * Android-free on purpose: the guard is part of the domain and runs in JVM tests.
 */
internal object RehangGuards {
    private const val MAX_REPORTED_DETAIL = 90

    /**
     * @param order indices into [artists], one per calendar slot.
     * @param artists painter of each painting, for the pacing check.
     * @return the first broken promise as a one-line message, or null.
     */
    fun violation(order: List<Int>, artists: List<String>): String? {
        if (order.size != artists.size) return "order has ${order.size} slots for ${artists.size} works"
        if (order.toSet().size != order.size) return "the same work stands on two dates"
        if (order.any { it < 0 || it >= artists.size }) return "order indexes outside the paintings"
        order.indices.forEach { slot ->
            if (Rehang.isAnchor(slot) && order[slot] != slot) {
                return "anchor $slot moved to ${order[slot]}"
            }
            if (Rehang.seasonAt(order[slot]) != Rehang.seasonAt(slot)) {
                return "slot $slot (${Rehang.seasonAt(slot)}) received ${order[slot]} (${Rehang.seasonAt(order[slot])})"
            }
            if (slot < order.lastIndex &&
                !Rehang.isAnchor(slot) && !Rehang.isAnchor(slot + 1) &&
                artists[order[slot]] == artists[order[slot + 1]]
            ) {
                val who = artists[order[slot]].take(MAX_REPORTED_DETAIL)
                return "painter $who stands on slots $slot and ${slot + 1}"
            }
        }
        return null
    }
}
