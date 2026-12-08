package com.dailymasterpiece.app.data.db

import com.dailymasterpiece.app.domain.EditionIds

/**
 * 下载来的一年版内容是否可信。任何一条不合格都不安装：日历宁可停在旧年，
 * 也不要在某一天出现空画或错配的诗。
 */
object EditionContent {
    fun isValid(year: Int, paintings: List<Painting>, poems: List<Poem>): Boolean {
        val slots = EditionIds.SLOTS_PER_YEAR
        if (paintings.size != slots || poems.size != slots) return false
        if (paintings.any { EditionIds.yearOf(it.id) != year }) return false
        val ids = paintings.map { it.id }.toSet()
        if (ids.size != slots) return false
        return poems.all { poem ->
            EditionIds.yearOf(poem.id) == year &&
                EditionIds.yearOf(poem.pairIndex) == year &&
                poem.id == poem.pairIndex &&
                poem.pairIndex in ids
        }
    }
}
