package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.Wings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The switcher is the only place a hall can appear. SMK, Yale and the
 * Smithsonian are back after their access paths were rebuilt; if one of them
 * is removed again, this test must be changed deliberately.
 */
class WingsTest {

    @Test
    fun reconnectedHallsAreInTheSwitcher() {
        val keys = Wings.all.map { it.key }.toSet()
        assertTrue(ExploreRepository.SOURCE_SMK in keys)
        assertTrue(ExploreRepository.SOURCE_YALE in keys)
        assertTrue(ExploreRepository.SOURCE_SI in keys)
    }

    @Test
    fun metAndNationalmuseumAreInTheSwitcher() {
        val keys = Wings.all.map { it.key }.toSet()
        assertTrue(ExploreRepository.SOURCE_MET in keys)
        assertTrue(ExploreRepository.SOURCE_NATIONALMUSEUM in keys)
    }

    @Test
    fun whitneyAndPinakothekAreInTheSwitcher() {
        val keys = Wings.all.map { it.key }.toSet()
        assertTrue(ExploreRepository.SOURCE_WHITNEY in keys)
        assertTrue(ExploreRepository.SOURCE_PINAKOTHEK in keys)
        assertEquals("惠特尼", Wings.all.single { it.key == ExploreRepository.SOURCE_WHITNEY }.name)
        assertEquals("巴伐利亚绘画馆", Wings.all.single { it.key == ExploreRepository.SOURCE_PINAKOTHEK }.name)
    }

    @Test
    fun capodimonteIsInTheSwitcher() {
        assertTrue(ExploreRepository.SOURCE_CAPODIMONTE in Wings.all.map { it.key })
        assertEquals("卡波迪蒙特", Wings.all.single { it.key == ExploreRepository.SOURCE_CAPODIMONTE }.name)
    }

    @Test
    fun everyWingHasAUniqueKeyAndLabel() {
        assertEquals(Wings.all.size, Wings.all.map { it.key }.distinct().size)
        assertEquals(Wings.all.size, Wings.all.map { it.name }.distinct().size)
        assertTrue(Wings.all.none { it.name.isBlank() })
    }

    @Test
    fun onlyHallsWithoutAKeywordEndpointAreMarkedUnsearchable() {
        val unsearchable = Wings.all.filterNot { it.searchable }.map { it.key }.toSet()
        assertEquals(
            setOf(ExploreRepository.SOURCE_RIJKS, ExploreRepository.SOURCE_TRETYAKOV),
            unsearchable
        )
    }
}
