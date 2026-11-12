package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreFilter
import com.dailymasterpiece.app.data.repo.ExploreItem
import org.junit.Assert.assertEquals
import org.junit.Test

class ExploreFilterTest {
    private val items = listOf(
        ExploreItem("1", "Water Lilies", "Claude Monet", "u", "p", "油画"),
        ExploreItem("2", "Night-Shining White", "Han Gan", "u", "p", "中国画"),
        ExploreItem("3", "The Great Wave", "Katsushika Hokusai", "u", "p", "中国画"),
        ExploreItem("4", "The Dance Class", "Edgar Degas", "u", "p", "油画")
    )

    @Test
    fun categoryFilterOil() = assertEquals(2, ExploreFilter.apply(items, "油画", "").size)

    @Test
    fun categoryFilterChinese() = assertEquals(2, ExploreFilter.apply(items, "中国画", "").size)

    @Test
    fun queryMatchesArtistEn() = assertEquals(1, ExploreFilter.apply(items, "全部", "monet").size)

    @Test
    fun queryMatchesTitle() = assertEquals(1, ExploreFilter.apply(items, "全部", "wave").size)

    @Test
    fun queryCaseInsensitive() = assertEquals(1, ExploreFilter.apply(items, "全部", "MONET").size)

    @Test
    fun allCategoryNoQuery() = assertEquals(4, ExploreFilter.apply(items, "全部", "").size)
}
