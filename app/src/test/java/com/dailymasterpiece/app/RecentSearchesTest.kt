package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.RecentSearches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecentSearchesTest {
    @Test
    fun newestQueryComesFirstAndDuplicatesCollapse() {
        val list = RecentSearches.add(RecentSearches.add(emptyList(), "莫奈"), "梵高")
        assertEquals(listOf("梵高", "莫奈"), list)
        assertEquals(listOf("莫奈", "梵高"), RecentSearches.add(list, "莫奈"))
        assertEquals(listOf("monet", "梵高", "莫奈"), RecentSearches.add(RecentSearches.add(list, "Monet"), "monet"))
    }

    @Test
    fun historyIsBoundedAndBlankQueriesAreIgnored() {
        var list = emptyList<String>()
        repeat(12) { list = RecentSearches.add(list, "q$it") }
        assertEquals(RecentSearches.MAX, list.size)
        assertEquals("q11", list.first())
        assertEquals(list, RecentSearches.add(list, "   "))
        assertNull(RecentSearches.normalize("\n\t"))
    }

    @Test
    fun encodeDecodeSurvivesSeparatorsAndControlCharacters() {
        val encoded = RecentSearches.encode(listOf("莫奈", "Claude Monet", "莫奈", "a\nb"))
        val decoded = RecentSearches.decode(encoded)
        assertEquals(listOf("莫奈", "Claude Monet", "a b"), decoded)
        assertEquals(decoded, RecentSearches.decode(RecentSearches.encode(decoded)))
        assertEquals(emptyList<String>(), RecentSearches.decode(null))
    }
}
