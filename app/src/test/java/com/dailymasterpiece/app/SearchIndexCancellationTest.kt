package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.repo.PaintingSource
import com.dailymasterpiece.app.data.search.SearchIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * 本地索引构建：普通加载失败回退为空文档集；协程取消必须向上传播，
 * 不能被 `catch (Exception)` 吞成一个空索引。
 */
class SearchIndexCancellationTest {

    private class FakePaintings(private val failure: Throwable?) : PaintingSource {
        override suspend fun all(): List<Painting> {
            failure?.let { throw it }
            return emptyList()
        }
        override suspend fun byId(id: Int): Painting? = null
    }

    @Test
    fun cancellationFromDailySourcePropagatesInsteadOfBecomingEmptyIndex() {
        val index = SearchIndex(paintings = FakePaintings(CancellationException("cancelled")))
        assertThrows(CancellationException::class.java) {
            runBlocking { index.documentCount() }
        }
    }

    @Test
    fun ordinaryLoadFailureFallsBackToEmptyDocumentSet() = runBlocking {
        val index = SearchIndex(paintings = FakePaintings(IOException("boom")))
        assertEquals(0, index.documentCount())
        assertTrue(index.search("monet").isEmpty())
    }
}
