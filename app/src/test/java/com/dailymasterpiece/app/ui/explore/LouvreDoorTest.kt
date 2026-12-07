package com.dailymasterpiece.app.ui.explore

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.domain.Museums
import com.dailymasterpiece.app.ui.common.Wings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卢浮宫的 cgu 只允许私人语境与博物馆学/教学/科研用途，公网分发需 Rmn-GP 书面授权，
 * 与消费级 App 的口径冲突。按决定降级为「仅检索可达」：不进挂画墙门排、
 * 不带随包门图，但仍保留 wing、全局检索与筛选，并回链条目永久链接。
 */
class LouvreDoorTest {

    @Test
    fun louvreHasNoRailDoorAfterTheRightsDowngrade() {
        assertFalse("a search-only source must not own a rail door",
            MuseumDoors.all.any { it.wing.key == ExploreRepository.SOURCE_LOUVRE })
        assertFalse(MuseumDoors.visible(siConfigured = true)
            .any { it.wing.key == ExploreRepository.SOURCE_LOUVRE })
        assertFalse(MuseumDoors.visible(siConfigured = false)
            .any { it.wing.key == ExploreRepository.SOURCE_LOUVRE })
    }

    @Test
    fun louvreStaysRegisteredAndSearchable() {
        val wing = Wings.all.single { it.key == ExploreRepository.SOURCE_LOUVRE }
        assertEquals("卢浮宫", wing.name)
        assertTrue(wing.searchable)
        assertTrue(ExploreRepository.SEARCH_ALL_SOURCES.contains(ExploreRepository.SOURCE_LOUVRE))
    }

    @Test
    fun louvreRightsStayNonOpenAndUnchanged() {
        val id = "${ExploreRepository.SOURCE_LOUVRE}-cl010052603"
        assertEquals("馆方版权 · 仅个人研习", Museums.rightsForId(id))
        assertFalse(Museums.isOpenAccess(id))
    }

    @Test
    fun louvreItemsLinkBackToTheirObjectPage() {
        assertEquals(
            "https://collections.louvre.fr/ark:/53355/cl010052603",
            Museums.sourceUrlFor("${ExploreRepository.SOURCE_LOUVRE}-cl010052603")
        )
        // 不回链的来源保持 null，避免详情页出现空行。
        assertNull(Museums.sourceUrlFor("${ExploreRepository.SOURCE_NGL}-L995"))
        assertNull(Museums.sourceUrlFor("cleveland-1234"))
    }
}
