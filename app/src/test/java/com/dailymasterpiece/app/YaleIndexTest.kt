package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.YaleIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Yale cannot be browsed live because its LUX endpoint answers with a WAF
 * challenge; the curated index is the product's fallback, so it must behave
 * like any other read-only hall.
 */
class YaleIndexTest {

    private val sample = """
        [{"id":"4907","title":"End of Lake Geneva","artist":"Francis Danby","image":"https://images.collections.yale.edu/iiif/2/ycba:a/full/!800,800/0/default.jpg","print":"https://images.collections.yale.edu/iiif/2/ycba:a/full/!2400,2400/0/default.jpg","category":"油画"},
         {"id":"5018","title":"Staffa, Fingal's Cave","artist":"J. M. W. Turner","image":"https://images.collections.yale.edu/iiif/2/ycba:b/full/!800,800/0/default.jpg","print":"https://images.collections.yale.edu/iiif/2/ycba:b/full/!2400,2400/0/default.jpg","category":"油画"}]
    """.trimIndent()

    private fun index() = YaleIndex.fromJson(sample)

    @Test
    fun browseWindowsTheCuratedIndex() = runBlocking {
        val items = index().browse(1, seed = 7)
        assertEquals(1, items.size)
        assertTrue(items.first().id.startsWith("${ExploreRepository.SOURCE_YALE}-"))
        assertTrue(items.first().imageUrl.contains("/!800,800/"))
    }

    @Test
    fun searchMatchesTitleAndArtist() = runBlocking {
        assertEquals("Staffa, Fingal's Cave", index().search("turner", 10).first().title)
        assertTrue(index().search("constable", 10).isEmpty())
    }

    @Test
    fun emptyIndexIsSilent() = runBlocking {
        assertTrue(YaleIndex.empty().browse(24).isEmpty())
        assertTrue(YaleIndex.empty().search("turner", 24).isEmpty())
    }
}
