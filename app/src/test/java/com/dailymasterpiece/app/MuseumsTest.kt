package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.CollectionIndex
import com.dailymasterpiece.app.domain.Museums
import com.dailymasterpiece.app.ui.explore.exhibitionCredit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Provenance is inferred from the artwork id prefix, so the prefix table must
 * cover every id the assets actually contain. The regression this pins: the
 * themed shows use `ngaidx-` for the bundled NGA index, which the old detail
 * screen did not know, and 466 of 592 works opened as "Cleveland".
 */
class MuseumsTest {
    private val collections = CollectionIndex.fromJson(
        File("src/main/assets/collections.json").readText()
    )

    @Test
    fun everyExhibitionWorkResolvesToAKnownMuseum() {
        val works = collections.all.flatMap { it.works }
        assertTrue("collections asset is empty", works.isNotEmpty())
        for (work in works) {
            assertNotEquals(
                "unknown id prefix in ${work.id}",
                Museums.OPEN_ACCESS,
                Museums.forId(work.id)
            )
        }
        assertTrue("the NGA index prefix disappeared", works.any { it.id.startsWith("ngaidx-") })
    }

    @Test
    fun ngaIndexAndNgaRuntimeIdsShareOneMuseum() {
        assertEquals(Museums.NGA, Museums.forId("ngaidx-282"))
        assertEquals(Museums.NGA, Museums.forId("nga-256"))
    }

    @Test
    fun clevelandBareNumbersStayCleveland() {
        assertEquals(Museums.CLEVELAND, Museums.forId("1916.802"))
        assertEquals(Museums.CLEVELAND, Museums.forId("cleveland-1916.802"))
    }

    @Test
    fun anUnknownPrefixIsNotBlamedOnCleveland() {
        // Better no attribution than a wrong one.
        assertEquals(Museums.OPEN_ACCESS, Museums.forId("seed-42"))
        assertEquals(Museums.OPEN_ACCESS, Museums.forId("unknown-1"))
    }

    @Test
    fun curatedFamousPrefixKeepsItsMuseumAndRights() {
        assertEquals(Museums.CLEVELAND, Museums.forId("famous-cleveland-1"))
        assertEquals(Museums.VA, Museums.forId("famous-va-extra-constable-house"))
        assertEquals(Museums.MET, Museums.forId("famous-met-1"))
        assertEquals(Museums.TRETYAKOV, Museums.forId("famous-tretyakov-1"))
        assertEquals("馆方版权 · 仅个人研习", Museums.rightsForId("famous-dpm-1"))
        assertEquals("公有领域图像 · API 限非商业", Museums.rightsForId("famous-va-extra-blake"))
    }

    @Test
    fun everySeedMuseumHasABadgeName() {
        val seed = Json.parseToJsonElement(
            File("src/main/assets/seed_paintings.json").readText()
        ).jsonArray
        val museums = seed.map { it.jsonObject.getValue("museum").jsonPrimitive.content }.toSet()
        assertEquals("seed museum set changed", 9, museums.size)
        for (museum in museums) {
            val badge = Museums.shortName(museum)
            assertNotEquals("$museum has no badge", "OPEN ACCESS", badge)
            assertFalse(badge.isBlank())
        }
    }

    @Test
    fun nationalmuseumPrefixResolvesToItsOwnLabel() {
        assertEquals(Museums.NATIONALMUSEUM, Museums.forId("nationalmuseum-15121"))
        assertEquals("公有领域图像 · Nationalmuseum", Museums.rightsForId("nationalmuseum-15121"))
        assertEquals("NATIONALMUSEUM", Museums.shortName(Museums.NATIONALMUSEUM))
        assertTrue(Museums.isOpenAccess("nationalmuseum-15121"))
    }

    @Test
    fun rightsFollowTheNoticeTable() {
        // Getty is CC BY (attribution required), 故宫 / Tretyakov are museum
        // copyright — none of them may inherit the blanket "公共领域" line.
        assertEquals("CC BY 4.0 · 需署名", Museums.rightsForId("getty-1"))
        assertEquals("馆方版权 · 仅个人研习", Museums.rightsForId("dpm-1"))
        assertEquals("馆方版权 · 仅个人研习", Museums.rightsForId("tretyakov-1"))
        assertEquals("开放数据 · CC0", Museums.rightsForId("ngaidx-1"))
        assertEquals("公有领域图像 · API 限非商业", Museums.rightsForId("va-O1"))
    }

    @Test
    fun withdrawnMuseumWorksStayOutOfTheThemedHangs() {
        // SMK / Yale / Smithsonian can no longer serve exhibition images:
        // SMK's IIIF hosts time out, Yale's Lux answers with a WAF challenge,
        // and Smithsonian's IDS takes 30 s for an 800 px JPEG. A stale work in
        // collections.json would put a broken frame back on a wall.
        val ids = collections.all.flatMap { it.works }.map { it.id }
        for (prefix in listOf("smk-", "yale-", "si-")) {
            assertTrue(
                "withdrawn source $prefix still hangs in an exhibition",
                ids.none { it.startsWith(prefix) }
            )
        }
    }

    @Test
    fun aShowBorrowingCopyrightWorksDoesNotCallItselfOpenAccess() {
        val eastAsian = collections.all.first { show -> show.works.any { it.id.startsWith("dpm-") } }
        assertFalse(exhibitionCredit(eastAsian).contains("开放馆藏"))

        val openOnly = collections.all.first { show -> show.works.all { Museums.isOpenAccess(it.id) } }
        assertTrue(exhibitionCredit(openOnly).contains("开放馆藏"))
    }
}
