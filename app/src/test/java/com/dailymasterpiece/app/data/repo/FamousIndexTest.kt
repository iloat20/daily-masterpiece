package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.FakeClevelandApi
import com.dailymasterpiece.app.FakeExploreDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FamousIndexTest {

    private val index = FamousIndex.fromJson(
        File("src/main/assets/famous_24.json").readText()
    )

    @Test fun everyWingHasACuratedFirstScreen() {
        val expected = mapOf(
            ExploreRepository.SOURCE_CLEVELAND to 24,
            ExploreRepository.SOURCE_VA to 24,
            ExploreRepository.SOURCE_RIJKS to 18,
            ExploreRepository.SOURCE_GETTY to 24,
            ExploreRepository.SOURCE_MET to 6,
            ExploreRepository.SOURCE_TRETYAKOV to 23,
            ExploreRepository.SOURCE_DPM to 24,
            ExploreRepository.SOURCE_NGA to 24,
            ExploreRepository.SOURCE_MIA to 24
        )
        expected.forEach { (source, count) ->
            assertEquals("$source curated count", count, index.count(source))
            assertEquals("$source first screen", minOf(count, 24), index.items(source, 24).size)
        }
    }

    @Test fun curatedRowsAreUniqueAndRenderable() {
        val sources = listOf(
            ExploreRepository.SOURCE_CLEVELAND,
            ExploreRepository.SOURCE_VA,
            ExploreRepository.SOURCE_RIJKS,
            ExploreRepository.SOURCE_GETTY,
            ExploreRepository.SOURCE_MET,
            ExploreRepository.SOURCE_TRETYAKOV,
            ExploreRepository.SOURCE_DPM,
            ExploreRepository.SOURCE_NGA,
            ExploreRepository.SOURCE_MIA
        )
        val all = sources.flatMap { index.items(it, 24) }
        assertEquals(191, all.size)
        assertEquals("duplicate ids", all.size, all.map { it.id }.toSet().size)
        assertEquals("duplicate images", all.size, all.map { it.imageUrl }.toSet().size)
        all.forEach { item ->
            assertTrue("blank title: ${item.id}", item.title.isNotBlank())
            assertTrue("blank artist: ${item.id}", item.artist.isNotBlank())
            assertTrue("bad image: ${item.id}", item.imageUrl.startsWith("https://"))
            assertTrue("bad print: ${item.id}", item.printUrl.startsWith("https://"))
        }
    }

    @Test fun tretyakovDoesNotClaimThe1880Original() {
        val titles = index.items(ExploreRepository.SOURCE_TRETYAKOV, 24).map { it.title }
        assertFalse(titles.any { it.contains("第聂伯") || it.contains("Dnieper", true) })
        assertEquals(23, titles.size)
    }

    @Test fun fullScreensAreCappedWithoutChangingOrder() {
        val all = index.items(ExploreRepository.SOURCE_CLEVELAND, 24)
        val ten = index.items(ExploreRepository.SOURCE_CLEVELAND, 10)
        assertEquals(all.take(10), ten)
    }

    @Test fun sourceIdsCoverMuseumExtras() {
        assertEquals(ExploreRepository.SOURCE_DPM, FamousIndex.sourceOf("dpm-8e4259c3d9c0401fa38948b9cc44e312"))
        assertEquals(ExploreRepository.SOURCE_MIA, FamousIndex.sourceOf("mia-10436"))
        assertEquals(ExploreRepository.SOURCE_VA, FamousIndex.sourceOf("famous-va-extra-constable-house"))
        assertEquals(ExploreRepository.SOURCE_CLEVELAND, FamousIndex.sourceOf("famous-cleveland-1"))
    }

    @Test fun browseReturnsTheCuratedWallAndCachesItsCards() = runBlocking {
        val api = FakeClevelandApi(emptyMap())
        val dao = FakeExploreDao()
        val repo = ExploreRepository(api, dao, famousIndex = index)

        val result = repo.browse(ExploreRepository.SOURCE_CLEVELAND, 24)

        assertEquals(24, result.items.size)
        assertFalse(result.degraded)
        assertTrue("curated browse must not call the live API", api.queriedTypes.isEmpty())
        val first = result.items.first()
        assertNotNull("detail page cannot reopen ${first.id}", repo.byId(first.id))
    }

    @Test fun tretyakovAddsThePinnedDnieperAfterTheCuratedWall() = runBlocking {
        val repo = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), famousIndex = index)

        val result = repo.browse(ExploreRepository.SOURCE_TRETYAKOV, 24)

        assertEquals(24, result.items.size)
        assertEquals(TretyakovHighlights.pinned.id, result.items.first().id)
        assertEquals("第聂伯河上的月夜（1882 年复作）", result.items.first().title)
    }
}
