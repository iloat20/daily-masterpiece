package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.net.SiEnvelope
import com.dailymasterpiece.app.data.net.SiPage
import com.dailymasterpiece.app.data.net.SmithsonianApi
import com.dailymasterpiece.app.data.repo.ExploreRepository
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SI 未配置 Key 时不得向 api.si.edu 扇出任何请求。
 * BuildConfig.SI_API_KEY 是编译期常量，测试无法翻转，所以「是否参与」由构造参数
 * [ExploreRepository] 的 `siEnabled` 注入；这里用一被调用就失败的 fake 证明门禁生效，
 * 并用对照 fake 证明已配置时路径行为不变。
 */
class SiSourceGateTest {

    /** 任何一次调用都视为违反门禁，直接让测试失败。 */
    private class FailOnCallSiApi : SmithsonianApi {
        override suspend fun search(q: String, rows: Int, start: Int, key: String): SiEnvelope =
            throw AssertionError("Smithsonian must not be requested when SI is disabled")
    }

    private class RecordingSiApi : SmithsonianApi {
        val queries = mutableListOf<String>()
        override suspend fun search(q: String, rows: Int, start: Int, key: String): SiEnvelope {
            queries.add(q)
            return SiEnvelope(status = 200, response = SiPage(rowCount = 0, rows = emptyList()))
        }
    }

    private fun buildRepo(siApi: SmithsonianApi?, siEnabled: Boolean) = ExploreRepository(
        FakeClevelandApi(emptyMap()), FakeExploreDao(), siApi = siApi, siEnabled = siEnabled
    )

    @Test
    fun disabled_globalSearchDoesNotFanOutToSi() = runBlocking {
        val si = FailOnCallSiApi()
        val result = buildRepo(si, siEnabled = false).searchAll("whistler").last()

        assertFalse(result.items.any { it.id.startsWith("si-") })
    }

    @Test
    fun disabled_browseDoesNotCallSiApi() = runBlocking {
        val si = FailOnCallSiApi()
        val result = buildRepo(si, siEnabled = false).browse(ExploreRepository.SOURCE_SI)

        assertTrue(result.items.isEmpty())
    }

    @Test
    fun disabled_sourceSearchDoesNotCallSiApi() = runBlocking {
        val si = FailOnCallSiApi()
        val result = buildRepo(si, siEnabled = false)
            .search(ExploreRepository.SOURCE_SI, "whistler")

        assertTrue(result.items.isEmpty())
        assertFalse(result.degraded)
    }

    @Test
    fun enabled_browseAndSearchStillReachSiApi() = runBlocking {
        val si = RecordingSiApi()
        val repo = buildRepo(si, siEnabled = true)

        repo.browse(ExploreRepository.SOURCE_SI)
        repo.search(ExploreRepository.SOURCE_SI, "whistler")

        assertTrue("browse must hit the SI endpoint when configured", si.queries.isNotEmpty())
        assertTrue("search must hit the SI endpoint when configured", si.queries.size >= 2)
    }

    @Test
    fun registryStillListsSiEvenWhenDisabled() {
        // 注册表 / 门排语义不变：常量清单里仍保留 SI，只是运行时不扇出。
        assertTrue(ExploreRepository.SEARCH_ALL_SOURCES.contains(ExploreRepository.SOURCE_SI))
        assertEquals(
            "si",
            ExploreRepository.SOURCE_SI
        )
    }
}
