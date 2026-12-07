package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.ExploreCache
import com.dailymasterpiece.app.data.repo.ExploreRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 浏览缓存的回退边界：
 *  - 某馆成功返回空结果 = 当前确实没有内容，陈旧缓存必须被清掉，而不是继续展示；
 *  - 只有网络异常（异常路径）才回退到上一轮缓存。
 * （协程取消的传播由 ExploreRepositoryTest.refreshRethrowsCancellation 覆盖。）
 */
class ExploreRepositoryCacheTest {

    private suspend fun seededDao(): FakeExploreDao {
        val dao = FakeExploreDao()
        dao.insertAll(
            listOf(
                ExploreCache(
                    sourceId = "old",
                    source = "cleveland:",
                    title = "Cached",
                    artist = "A",
                    imageUrl = "https://x",
                    printUrl = "https://x",
                    category = "油画",
                    fetchedAt = 1L
                )
            )
        )
        return dao
    }

    @Test
    fun emptySuccessfulResultClearsBrowseCacheInsteadOfFallingBack() = runBlocking {
        val dao = seededDao()
        val api = FakeClevelandApi(emptyMap())
        val repo = ExploreRepository(api, dao)

        val items = repo.refresh()

        assertTrue("an honest empty result must stay empty", items.isEmpty())
        assertFalse(
            "stale browse rows must be dropped after an empty successful refresh",
            dao.store.values.any { it.source == "cleveland:" }
        )
    }

    @Test
    fun networkErrorStillFallsBackToTheBrowseCache() = runBlocking {
        val dao = seededDao()
        val api = object : com.dailymasterpiece.app.data.net.ClevelandApi {
            override suspend fun list(
                hasImage: Int, limit: Int, skip: Int, type: String?, q: String?
            ): com.dailymasterpiece.app.data.net.ClevelandResponse =
                throw RuntimeException("network down")
        }
        val repo = ExploreRepository(api, dao)

        val items = repo.refresh()

        assertEquals(1, items.size)
        assertEquals("Cached", items.first().title)
    }

}
