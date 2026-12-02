package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.ui.common.Wings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The switcher is the only place a hall can appear. SMK, Yale and the
 * Smithsonian all had to be withdrawn: their image hosts either hang (SMK),
 * answer with a WAF challenge (Yale), or serve a screen-size JPEG in 30 s
 * (Smithsonian IDS). Keeping a chip that opens an empty room is worse than
 * removing it.
 */
class WingsTest {

    @Test
    fun withdrawnHallsAreNotInTheSwitcher() {
        val keys = Wings.all.map { it.key }.toSet()
        assertFalse(ExploreRepository.SOURCE_SMK in keys)
        assertFalse(ExploreRepository.SOURCE_YALE in keys)
        assertFalse(ExploreRepository.SOURCE_SI in keys)
    }

    @Test
    fun metAndNationalmuseumAreInTheSwitcher() {
        val keys = Wings.all.map { it.key }.toSet()
        assertTrue(ExploreRepository.SOURCE_MET in keys)
        assertTrue(ExploreRepository.SOURCE_NATIONALMUSEUM in keys)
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
