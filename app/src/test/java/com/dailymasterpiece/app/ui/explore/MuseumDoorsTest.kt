package com.dailymasterpiece.app.ui.explore

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.Wings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The museum rail is the complete list of registered museums: museum
 * admission no longer depends on catalogue size, so every wing owns a door
 * with a bundled cover, a credit and an inventory. The only hidden door is
 * the Smithsonian while no API key is configured.
 */
class MuseumDoorsTest {
    @Test
    fun doorsFollowWingOrderAndMapToRegisteredWings() {
        val doorKeys = MuseumDoors.all.map { it.wing.key }
        assertEquals(doorKeys, Wings.all.map { it.key }.filter { it in doorKeys })
        assertTrue(Wings.all.map { it.key }.containsAll(doorKeys))
    }

    @Test
    fun everyDoorHasACoverCreditAndInventory() {
        assertTrue(MuseumDoors.all.all { it.cover != 0 })
        assertTrue(MuseumDoors.all.all { it.artist.isNotBlank() })
        assertTrue(MuseumDoors.all.all { it.works > 0 })
    }

    @Test
    fun everyRegisteredWingHasADoorRegardlessOfSize() {
        assertEquals(Wings.all.map { it.key }, MuseumDoors.all.map { it.wing.key })
        assertEquals(MuseumDoors.all, MuseumDoors.visible(siConfigured = true))
    }

    @Test
    fun smallMuseumsGetADoorToo() {
        val visible = MuseumDoors.visible(siConfigured = true).map { it.wing.key }.toSet()
        assertTrue(ExploreRepository.SOURCE_NATIONALMUSEUM in visible) // 187 works
        assertTrue(ExploreRepository.SOURCE_PUSHKIN in visible)        // 55 works
        assertTrue(ExploreRepository.SOURCE_LOUVRE in visible)         // 560 works
        assertTrue(ExploreRepository.SOURCE_WHITNEY in visible)
        assertTrue(ExploreRepository.SOURCE_PINAKOTHEK in visible)
        assertTrue(ExploreRepository.SOURCE_CAPODIMONTE in visible)
    }

    @Test
    fun unconfiguredSmithsonianDoorIsHiddenWithoutTouchingOtherMuseums() {
        val visible = MuseumDoors.visible(siConfigured = false)
        assertTrue(visible.none { it.wing.key == ExploreRepository.SOURCE_SI })
        assertEquals(
            MuseumDoors.visible(siConfigured = true).filterNot {
                it.wing.key == ExploreRepository.SOURCE_SI
            },
            visible
        )
    }

    @Test
    fun reconnectedMuseumsHaveADoor() {
        val visible = MuseumDoors.visible(siConfigured = true).map { it.wing.key }.toSet()
        assertTrue(ExploreRepository.SOURCE_SMK in visible)
        assertTrue(ExploreRepository.SOURCE_SI in visible)
        assertTrue(ExploreRepository.SOURCE_YALE in visible)
    }
}
