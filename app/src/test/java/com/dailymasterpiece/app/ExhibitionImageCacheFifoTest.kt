package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.img.ExhibitionImageCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.LinkedHashMap

/** 负缓存的 FIFO 淘汰策略：纯函数，不依赖磁盘或协程作用域。 */
class ExhibitionImageCacheFifoTest {

    @Test
    fun evictsOldestWhenCapacityIsFull() {
        val map = LinkedHashMap<String, Int>()
        ExhibitionImageCache.putBoundedFIFO(map, "a", 1, 3)
        ExhibitionImageCache.putBoundedFIFO(map, "b", 2, 3)
        ExhibitionImageCache.putBoundedFIFO(map, "c", 3, 3)

        val evicted = ExhibitionImageCache.putBoundedFIFO(map, "d", 4, 3)

        assertEquals("a", evicted)
        assertEquals(listOf("b", "c", "d"), map.keys.toList())
        assertEquals(3, map.size)
    }

    @Test
    fun reinsertingExistingKeyDoesNotEvict() {
        val map = LinkedHashMap<String, Int>()
        ExhibitionImageCache.putBoundedFIFO(map, "a", 1, 3)
        ExhibitionImageCache.putBoundedFIFO(map, "b", 2, 3)
        ExhibitionImageCache.putBoundedFIFO(map, "c", 3, 3)

        val evicted = ExhibitionImageCache.putBoundedFIFO(map, "a", 10, 3)

        assertNull(evicted)
        assertEquals(3, map.size)
        assertEquals(10, map["a"])
    }

    @Test
    fun underCapacityNothingIsEvicted() {
        val map = LinkedHashMap<String, Int>()
        assertNull(ExhibitionImageCache.putBoundedFIFO(map, "a", 1, 5))
        assertNull(ExhibitionImageCache.putBoundedFIFO(map, "b", 2, 5))
        assertEquals(listOf("a", "b"), map.keys.toList())
    }
}
