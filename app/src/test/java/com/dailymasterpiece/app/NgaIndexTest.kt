package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.NgaIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NGA is served from a bundled index rather than a network call, so both the
 * window picker and the local keyword search have to behave like a real source.
 */
class NgaIndexTest {

    private val sample = """
        [{"id":"1","title":"The Old Musician","artist":"Edouard Manet","date":"1862","uuid":"aaa"},
         {"id":"2","title":"Woman with a Parasol","artist":"Claude Monet","date":"1875","uuid":"bbb"},
         {"id":"3","title":"Portrait of a Lady","artist":"Claude Monet","date":"1880","uuid":"ccc"}]
    """.trimIndent()

    private fun index() = NgaIndex.fromJson(sample)

    @Test
    fun browseWindowsTheIndex() = runBlocking {
        val items = index().browse(2, seed = 7)
        assertEquals(2, items.size)
        assertTrue(items.all { it.id.startsWith("${ExploreRepository.SOURCE_NGA}-") })
        assertTrue(items.all { it.category == "油画" })
    }

    @Test
    fun browseIsDeterministicForAGivenSeed() = runBlocking {
        val a = index().browse(2, seed = 42).map { it.id }
        val b = index().browse(2, seed = 42).map { it.id }
        assertEquals(a, b)
    }

    @Test
    fun browseReturnsEverythingWhenLimitExceedsCollection() = runBlocking {
        assertEquals(3, index().browse(10, seed = 1).size)
    }

    @Test
    fun imagesUseBothIiifSizes() = runBlocking {
        val item = index().browse(1, seed = 3).first()
        assertTrue(item.imageUrl.endsWith("/full/!800,800/0/default.jpg"))
        assertTrue(item.printUrl.endsWith("/full/!2400,2400/0/default.jpg"))
        assertTrue(item.imageUrl.startsWith("https://api.nga.gov/iiif/"))
    }

    @Test
    fun searchMatchesArtistCaseInsensitively() = runBlocking {
        val hits = index().search("MONET", 40)
        assertEquals(2, hits.size)
        assertTrue(hits.all { it.artist.contains("Monet") })
    }

    @Test
    fun searchRanksTitleMatchesFirst() = runBlocking {
        // "Woman with a Parasol" carries the query in the title, the other work
        // only in its artist, so it has to come first.
        val hits = index().search("woman", 40)
        assertEquals("Woman with a Parasol", hits.first().title)
    }

    @Test
    fun searchMissReturnsNothing() = runBlocking {
        assertTrue(index().search("turner", 40).isEmpty())
    }

    @Test
    fun emptyIndexIsSilent() = runBlocking {
        assertTrue(NgaIndex.empty().browse(24).isEmpty())
        assertTrue(NgaIndex.empty().search("monet", 40).isEmpty())
    }
}
