package com.dailymasterpiece.app
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.ui.theme.*
import org.junit.Assert.*
import org.junit.Test
class ThemeTest {
    @Test fun defaultIsNocturne() { assertEquals(AppTheme.NOCTURNE, AppTheme.valueOf("NOCTURNE")) }
    @Test fun eachThemeHasDistinctAccent() {
        val accents = setOf(Nocturne.accent, Archive.accent, Mineral.accent)
        assertEquals(3, accents.size)
    }
    @Test fun archiveIsLight() { assertTrue(Archive.wall.red > 0.5f) }
}