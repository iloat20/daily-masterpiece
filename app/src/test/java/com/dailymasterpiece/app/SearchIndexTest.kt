package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.CollectionIndex
import com.dailymasterpiece.app.data.repo.FamousIndex
import com.dailymasterpiece.app.data.search.SearchIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchIndexTest {
    private val collections = CollectionIndex.fromJson(
        """
        [
          {
            "id": "c1",
            "title": "印象派",
            "note": "",
            "works": [
              {
                "id": "met-monet",
                "title": "Water Lilies",
                "artist": "Claude Monet",
                "image": "https://example.com/monet.jpg",
                "category": "油画",
                "year": 1906
              },
              {
                "id": "met-cezanne",
                "title": "Mont Sainte-Victoire",
                "artist": "Paul Cézanne",
                "image": "https://example.com/cezanne.jpg",
                "category": "油画",
                "year": 1904
              },
              {
                "id": "ngaidx-moon",
                "title": "第聂伯河上的月夜",
                "artist": "阿尔希普·库因芝",
                "image": "https://example.com/moon.jpg",
                "category": "油画",
                "year": 1880
              }
            ]
          }
        ]
        """.trimIndent()
    )

    private val famous = FamousIndex.fromJson(
        """
        [
          {
            "id": "famous-cleveland-1",
            "title": "星夜",
            "artist": "文森特·梵高",
            "image": "https://example.com/starry.jpg",
            "print": "https://example.com/starry.jpg",
            "category": "油画"
          }
        ]
        """.trimIndent()
    )

    private val index = SearchIndex(collections, famous)

    @Test
    fun chineseArtistAliasFindsEnglishArtist() = runBlocking {
        assertEquals("met-monet", index.search("莫奈").first().id)
        assertEquals("met-monet", index.search("莫内").first().id)
    }

    @Test
    fun englishQueryMatchesArtistWhenNamespaceIsShared() = runBlocking {
        assertEquals("met-monet", index.search("monet").first().id)
        assertEquals("met-cezanne", index.search("Cezanne").first().id)
    }

    @Test
    fun chineseTitleSubstringMatches() = runBlocking {
        assertEquals("ngaidx-moon", index.search("月夜").first().id)
    }

    @Test
    fun blankQueryReturnsNothing() = runBlocking {
        assertTrue(index.search("").isEmpty())
        assertTrue(index.search("   ").isEmpty())
        assertEquals(4, index.documentCount())
    }

    @Test
    fun byIdCanReopenALocalResultThatWasNeverCached() = runBlocking {
        assertEquals("met-monet", index.byId("met-monet")?.id)
        assertEquals(null, index.byId("missing"))
    }
}
