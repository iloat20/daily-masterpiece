package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ArtistAliases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Search is typed in Chinese but the Western catalogues index Latin names.
 * These cases pin the translation layer and the "do not ask the API" guard.
 */
class ArtistAliasesTest {
    @Test
    fun translatesTheCommonTransliterations() {
        assertEquals("Claude Monet", ArtistAliases.english("莫奈"))
        assertEquals("Vincent van Gogh", ArtistAliases.english("梵高"))
        assertEquals("Rembrandt van Rijn", ArtistAliases.english("伦勃朗"))
        assertEquals("Johannes Vermeer", ArtistAliases.english("维米尔"))
        assertEquals("Joseph Mallord William Turner", ArtistAliases.english("透纳"))
        assertEquals("Qi Baishi", ArtistAliases.english("齐白石"))
    }

    @Test
    fun ignoresMiddleDotsAndSpacesInTheQuery() {
        assertEquals("Vincent van Gogh", ArtistAliases.english("文森特·梵高"))
        assertEquals("Vincent van Gogh", ArtistAliases.english(" 凡·高 "))
        assertEquals("Leonardo da Vinci", ArtistAliases.english("列奥纳多·达·芬奇"))
    }

    @Test
    fun leavesLatinQueriesAlone() {
        assertNull(ArtistAliases.english("Monet"))
        assertFalse(ArtistAliases.isUnsearchableHan("Monet"))
    }

    @Test
    fun unknownChineseIsACleanMiss() {
        assertNull(ArtistAliases.english("山水"))
        assertTrue(ArtistAliases.isUnsearchableHan("山水"))
        // Mixed queries still have a Latin handle for the API.
        assertFalse(ArtistAliases.isUnsearchableHan("山水 landscape"))
    }

    @Test
    fun ambiguousSurnamesOnlyResolveInFull() {
        // 大卫 / 米勒 alone could be a title or another painter; the table keeps
        // the full name so a vague query is not silently rewritten.
        assertNull(ArtistAliases.english("大卫"))
        assertEquals("Jacques-Louis David", ArtistAliases.english("雅克-路易·大卫"))
        assertNull(ArtistAliases.english("米勒"))
        assertEquals("Jean-François Millet", ArtistAliases.english("让-弗朗索瓦·米勒"))
    }
}
