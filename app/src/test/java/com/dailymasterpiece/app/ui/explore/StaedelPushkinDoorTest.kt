package com.dailymasterpiece.app.ui.explore

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.Wings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Städel and the Pushkin both own a rail door: the Pushkin's 55 verified
 * paintings are enough now that admission no longer depends on catalogue
 * size. Both stay in the switcher with a searchable local index.
 */
class StaedelPushkinDoorTest {

    @Test
    fun staedelHasADoorWithABundledCover() {
        val door = MuseumDoors.all.single { it.wing.key == ExploreRepository.SOURCE_STAEDEL }

        assertEquals(697, door.works)
        assertTrue("staedel door needs a bundled cover", door.cover != 0)
        assertEquals("Arnold Böcklin", door.artist)

        val visible = MuseumDoors.visible(siConfigured = false)
        assertTrue(visible.any { it.wing.key == ExploreRepository.SOURCE_STAEDEL })
    }

    @Test
    fun pushkinHasADoorDespiteItsSmallCatalogue() {
        val door = MuseumDoors.all.single { it.wing.key == ExploreRepository.SOURCE_PUSHKIN }
        assertEquals(55, door.works)
        assertTrue("pushkin door needs a bundled cover", door.cover != 0)
        assertEquals("Claude Monet", door.artist)

        val wing = Wings.all.single { it.key == ExploreRepository.SOURCE_PUSHKIN }
        assertTrue("pushkin keeps its local index searchable", wing.searchable)
        assertTrue(MuseumDoors.visible(siConfigured = false)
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
