package com.dailymasterpiece.app.domain
import com.dailymasterpiece.app.data.db.Painting
/**
 * The running order is the curated calendar itself. Pacing (no painter twice in a
 * row, no wall for more than two days, famous and obscure works alternating) is
 * now decided once by the year builder in scripts/build_year_seed.mjs and shipped
 * inside the dataset, so the app must not shuffle it a second time.
 */
object DailySchedule {
    /** The printed order, kept for the base year and for tests. */
    fun order(paintings: List<Painting>): List<Int> = paintings.indices.toList()
    /** From 2027 the year is re-hung by the app itself — see [Rehang]. */
    fun order(paintings: List<Painting>, year: Int): List<Int> = Rehang.order(paintings, year)
}
