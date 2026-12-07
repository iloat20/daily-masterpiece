package com.dailymasterpiece.app.ui.explore

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.Wings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The National Gallery (London) catalogue clears the 500-work hall floor and
 * gets a rail door; it is registered in the switcher and resolves through the
 * global search.
 */
class NglDoorTest {

    @Test
    fun nglHasADoorAboveTheContentFloor() {
        val door = MuseumDoors.all.single { it.wing.key == ExploreRepository.SOURCE_NGL }

        assertEquals(2_606, door.works)
        assertTrue("ngl door needs a bundled cover", door.cover != 0)
        assertEquals("Vincent van Gogh", door.artist)
        assertTrue("2,606 works clears the ${MuseumDoors.MIN_WORKS}-work floor",
            door.works >= MuseumDoors.MIN_WORKS)

        val visible = MuseumDoors.visible(siConfigured = false)
        assertTrue(visible.any { it.wing.key == ExploreRepository.SOURCE_NGL })
    }

    @Test
    fun nglIsRegisteredInTheSwitcher() {
        val wing = Wings.all.single { it.key == ExploreRepository.SOURCE_NGL }
        assertEquals("伦敦国家美术馆", wing.name)
        assertTrue(wing.searchable)
    }
}
