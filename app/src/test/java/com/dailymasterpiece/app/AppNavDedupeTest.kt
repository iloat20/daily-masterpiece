package com.dailymasterpiece.app

import com.dailymasterpiece.app.ui.nav.ArtworkDetailKey
import com.dailymasterpiece.app.ui.nav.CollectionKey
import com.dailymasterpiece.app.ui.nav.ExploreDetailKey
import com.dailymasterpiece.app.ui.nav.navArgs
import com.dailymasterpiece.app.ui.nav.navRoute
import com.dailymasterpiece.app.ui.nav.shouldSkipNavigation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导航入栈幂等判断的回归测试。
 *
 * 判据必须是 route + 全部参数：同一目的地快速双击应跳过；
 * 同 route 不同参数（从画作 A 详情跳到画作 B 详情）属于不同目的地，不能误判。
 * 纯 JVM 单测：不构造 NavController / NavBackStack。
 */
class AppNavDedupeTest {

    @Test
    fun `same route and same args counts as duplicate`() {
        assertTrue(
            shouldSkipNavigation(
                currentRoute = "explore_detail",
                targetRoute = "explore_detail",
                currentArgs = mapOf("sourceId" to "p-318"),
                targetArgs = mapOf("sourceId" to "p-318"),
            )
        )
    }

    @Test
    fun `same route with different args is not a duplicate`() {
        assertFalse(
            shouldSkipNavigation(
                currentRoute = "artwork_detail",
                targetRoute = "artwork_detail",
                currentArgs = mapOf("id" to "318"),
                targetArgs = mapOf("id" to "319"),
            )
        )
    }

    @Test
    fun `different route is not a duplicate`() {
        assertFalse(
            shouldSkipNavigation(
                currentRoute = "collection",
                targetRoute = "explore_detail",
                currentArgs = mapOf("id" to "p-318"),
                targetArgs = mapOf("sourceId" to "p-318"),
            )
        )
    }

    @Test
    fun `null current route on the first stack entry is not a duplicate`() {
        assertFalse(
            shouldSkipNavigation(
                currentRoute = null,
                targetRoute = "today",
            )
        )
    }

    @Test
    fun `arg presence mismatch is not a duplicate`() {
        assertFalse(
            shouldSkipNavigation(
                currentRoute = "explore",
                targetRoute = "explore",
                currentArgs = emptyMap(),
                targetArgs = mapOf("source" to "wing"),
            )
        )
    }

    @Test
    fun `detail keys share a route but keep distinct painting ids`() {
        val first = ArtworkDetailKey(318)
        val second = ArtworkDetailKey(319)
        assertEquals(first.navRoute(), second.navRoute())
        assertEquals(mapOf("id" to "318"), first.navArgs())
        assertEquals(mapOf("id" to "319"), second.navArgs())
        assertFalse(
            shouldSkipNavigation(
                currentRoute = first.navRoute(),
                targetRoute = second.navRoute(),
                currentArgs = first.navArgs(),
                targetArgs = second.navArgs(),
            )
        )
    }

    @Test
    fun `detail and collection are different routes even with the same id`() {
        val detail = ExploreDetailKey("p-318")
        val collection = CollectionKey("p-318")
        assertFalse(detail.navRoute() == collection.navRoute())
    }
}
