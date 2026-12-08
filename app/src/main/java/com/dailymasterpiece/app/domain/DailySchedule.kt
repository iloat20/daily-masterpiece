package com.dailymasterpiece.app.domain
import com.dailymasterpiece.app.data.db.Painting
/**
 * The running order is the curated calendar itself. Pacing (no painter twice in a
 * row, no wall for more than two days, famous and obscure works alternating) is
 * now decided once by the year builder in scripts/build_year_seed.mjs and shipped
 * inside the dataset, so the app must not shuffle it a second time.
 */
object DailySchedule {
    fun order(paintings: List<Painting>): List<Int> = paintings.indices.toList()
}
