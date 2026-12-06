package com.dailymasterpiece.app.ui.explore

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.Wings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The museum rail is a visual entry, but it must stay a complete one: a new
 * wing or a missing drawable cannot silently drop a museum from the registry.
 * What is allowed to drop is a catalogue too thin to fill a hall.
 */
class MuseumDoorsTest {
    @Test
    fun everyWingHasADoorInWingOrder() {
        assertEquals(Wings.all.map { it.key }, MuseumDoors.all.map { it.wing.key })
    }

    @Test
    fun everyDoorHasACoverCreditAndInventory() {
        assertTrue(MuseumDoors.all.all { it.cover != 0 })
        assertTrue(MuseumDoors.all.all { it.artist.isNotBlank() })
        assertTrue(MuseumDoors.all.all { it.works > 0 })
    }

    @Test
    fun onlyMuseumsAboveTheContentFloorGetADoor() {
        val visible = MuseumDoors.visible(siConfigured = true)
        assertEquals(
            MuseumDoors.all.filter {
                it.works >= MuseumDoors.MIN_WORKS
            },
            visible
        )
        assertTrue(visible.all { it.works >= MuseumDoors.MIN_WORKS })
        assertTrue(visible.none { it.wing.key == ExploreRepository.SOURCE_NATIONALMUSEUM })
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

    @Test
    fun hiddenMuseumIsBelowTheFloorAndKeepsWingOrder() {
        val nationalmuseum = MuseumDoors.all.single {
            it.wing.key == ExploreRepository.SOURCE_NATIONALMUSEUM
        }
        assertTrue(nationalmuseum.works < MuseumDoors.MIN_WORKS)
        val visible = MuseumDoors.visible(siConfigured = true)
        assertEquals(
            Wings.all.map { it.key }.filter { key ->
                visible.any { it.wing.key == key }
            },
            visible.map { it.wing.key }
        )
    }
}
