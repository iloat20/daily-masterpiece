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
 * 卢浮宫不再因条款「降级为仅检索」：准入只看馆里有没有画，所以它和其他馆一样
 * 进挂画墙门排、带随包门图。权利口径不变——仍是馆方版权、仅个人研习，
 * 条目继续回链条目永久链接，公网分发仍须 Rmn-GP 授权。
 */
class LouvreDoorTest {

    @Test
    fun louvreHasARailDoorLikeEveryOtherMuseum() {
        val door = MuseumDoors.all.single { it.wing.key == ExploreRepository.SOURCE_LOUVRE }
        assertEquals(560, door.works)
        assertTrue("louvre door needs a bundled cover", door.cover != 0)
        assertEquals("Peter Paul Rubens", door.artist)
        assertTrue(MuseumDoors.visible(siConfigured = true)
            .any { it.wing.key == ExploreRepository.SOURCE_LOUVRE })
        assertTrue(MuseumDoors.visible(siConfigured = false)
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
