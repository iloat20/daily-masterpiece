package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.CollectionIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A collection is a shipped asset; these guard its shape and its image rules. */
class CollectionIndexTest {

    private val sample = """
        [{"id":"impressionism","title":"印象派的光影","note":"这一组把画架搬到了户外。",
          "tagline":"追着光走","credit":"10 位名家 · 3 家开放馆藏","works":[
          {"id":"seed-1","title":"A","artist":"莫奈","image":"https://openaccess-cdn.clevelandart.org/1/1_web.jpg","category":"油画","year":1870},
          {"id":"nga-2","title":"B","artist":"Monet","image":"https://api.nga.gov/iiif/abc-123/full/!800,800/0/default.jpg","category":"油画","year":1880}
        ]}]
    """.trimIndent()

    @Test
    fun parsesCollectionsAndKeepsTheCuratedOrder() {
        val collection = CollectionIndex.fromJson(sample).byId("impressionism")!!
        assertEquals("印象派的光影", collection.title)
        assertEquals(listOf("seed-1", "nga-2"), collection.works.map { it.id })
        // No month in the fixture: the list position fills in as the calendar.
        assertEquals(1, collection.month)
        // Thematic shows carry a curatorial line and a cross-collection credit.
        assertEquals("追着光走", collection.tagline)
        assertEquals("10 位名家 · 3 家开放馆藏", collection.credit)
        assertEquals(1870, collection.yearFrom)
        assertEquals(1880, collection.yearTo)
    }

    @Test
    fun forCalendarMonthResolvesTheMonthlyHang() {
        val index = CollectionIndex.fromJson(sample)
        assertEquals("印象派的光影", index.forCalendarMonth(1)?.title)
        assertNull(index.forCalendarMonth(2))
    }

    @Test
    fun unknownIdIsNull() {
        assertNull(CollectionIndex.fromJson(sample).byId("nope"))
        assertTrue(CollectionIndex.empty().all.isEmpty())
    }

    @Test
    fun downloadUrlFollowsEachSourcesRule() {
        val works = CollectionIndex.fromJson(sample).byId("impressionism")!!.works
        // Cleveland: the print derivative. NGA: the larger IIIF region.
        assertTrue(works[0].printUrl.endsWith("_print.jpg"))
        assertTrue(works[1].printUrl.endsWith("/full/!2400,2400/0/default.jpg"))
    }
}
