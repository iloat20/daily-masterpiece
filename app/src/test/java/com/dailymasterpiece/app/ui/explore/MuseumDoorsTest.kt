package com.dailymasterpiece.app.ui.explore

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.Wings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The museum rail is a visual entry, but it must stay a complete one: a door
 * cannot resolve to a wing that is not registered. A wing may lack a door when
 * its catalogue is below the content floor (Nationalmuseum) or it is
 * intentionally doorless and searchable only through global search (Pushkin).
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
