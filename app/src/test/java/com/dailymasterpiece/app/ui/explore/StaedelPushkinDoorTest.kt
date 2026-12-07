package com.dailymasterpiece.app.ui.explore

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.Wings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Städel clears the 500-work hall floor and gets a rail door; the Pushkin
 * catalogue is too thin for a hall and stays searchable only through global
 * search, so it must never appear in the door list.
 */
class StaedelPushkinDoorTest {

    @Test
    fun staedelHasADoorAboveTheContentFloor() {
        val door = MuseumDoors.all.single { it.wing.key == ExploreRepository.SOURCE_STAEDEL }

        assertEquals(697, door.works)
        assertTrue("staedel door needs a bundled cover", door.cover != 0)
        assertEquals("Arnold Böcklin", door.artist)
        assertTrue("697 works clears the ${MuseumDoors.MIN_WORKS}-work floor",
            door.works >= MuseumDoors.MIN_WORKS)

        val visible = MuseumDoors.visible(siConfigured = false)
        assertTrue(visible.any { it.wing.key == ExploreRepository.SOURCE_STAEDEL })
    }

    @Test
    fun pushkinIsRegisteredAsAWingButHasNoRailDoor() {
        val wing = Wings.all.single { it.key == ExploreRepository.SOURCE_PUSHKIN }
        assertTrue("pushkin keeps its local index searchable", wing.searchable)

        assertFalse(MuseumDoors.all.any { it.wing.key == ExploreRepository.SOURCE_PUSHKIN })
        assertFalse(MuseumDoors.visible(siConfigured = false)
            .any { it.wing.key == ExploreRepository.SOURCE_PUSHKIN })
    }

    @Test
    fun bothHallsAreRegisteredInTheSwitcher() {
        val keys = Wings.all.map { it.key }
        assertTrue(keys.contains(ExploreRepository.SOURCE_STAEDEL))
        assertTrue(keys.contains(ExploreRepository.SOURCE_PUSHKIN))
        assertEquals("施泰德", Wings.all.single { it.key == ExploreRepository.SOURCE_STAEDEL }.name)
        assertEquals("普希金", Wings.all.single { it.key == ExploreRepository.SOURCE_PUSHKIN }.name)
    }
}
