package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.repo.CollectionIndex
import com.dailymasterpiece.app.domain.Discovery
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
 * seasonal shows use `ngaidx-` for the bundled NGA index, which the old detail
 * screen did not know, and hundreds of works opened as "Cleveland".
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
        assertEquals("seed museum set changed", 16, museums.size)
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
    fun whitneyAndPinakothekPrefixesResolveMuseumRightsBadgeAndLink() {
        // Whitney: museum copyright, personal study only, links back to the object page.
        assertEquals(Museums.WHITNEY, Museums.forId("whitney-46345"))
        assertEquals("惠特尼美国艺术博物馆", Museums.WHITNEY)
        assertEquals("馆方版权 · 仅个人研习", Museums.rightsForId("whitney-46345"))
        assertFalse(Museums.isOpenAccess("whitney-46345"))
        assertEquals("WHITNEY", Museums.shortName(Museums.WHITNEY))
        assertEquals("https://whitney.org/collection/works/46345", Museums.sourceUrlFor("whitney-46345"))
        assertEquals("whitney", Discovery.wingOf(Museums.WHITNEY))
        // Pinakothek: CC BY-SA 3.0 images, attribution to the Bavarian State Painting Collections.
        assertEquals(Museums.PINAKOTHEK, Museums.forId("pinakothek-Qlx2QpQ4Xq"))
        assertEquals("巴伐利亚州立绘画收藏馆", Museums.PINAKOTHEK)
        assertEquals("CC BY-SA 3.0 · 需署名 Bayerische Staatsgemäldesammlungen", Museums.rightsForId("pinakothek-Qlx2QpQ4Xq"))
        assertTrue(Museums.isOpenAccess("pinakothek-Qlx2QpQ4Xq"))
        assertEquals("PINAKOTHEK", Museums.shortName(Museums.PINAKOTHEK))
        assertEquals("https://www.sammlung.pinakothek.de/en/artwork/Qlx2QpQ4Xq", Museums.sourceUrlFor("pinakothek-Qlx2QpQ4Xq"))
        assertEquals("pinakothek", Discovery.wingOf(Museums.PINAKOTHEK))
    }

    @Test
    fun capodimontePrefixResolvesMuseumRightsBadgeAndWgaLink() {
        // Capodimonte images come from the Web Gallery of Art, which allows
        // personal/educational use only; the detail page links back to WGA.
        val id = "capodimonte-t.tiziano.10.3.4paul3"
        assertEquals(Museums.CAPODIMONTE, Museums.forId(id))
        assertEquals("那不勒斯卡波迪蒙特博物馆", Museums.CAPODIMONTE)
        assertEquals("Web Gallery of Art 图像 · 仅个人研习", Museums.rightsForId(id))
        assertFalse(Museums.isOpenAccess(id))
        assertEquals("CAPODIMONTE", Museums.shortName(Museums.CAPODIMONTE))
        assertEquals("https://www.wga.hu/html/t/tiziano/10/3/4paul3.html", Museums.sourceUrlFor(id))
        assertEquals("capodimonte", Discovery.wingOf(Museums.CAPODIMONTE))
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
    fun reconnectedMuseumWorksAreNotSilentlyHungInOldExhibitions() {
        // A stale id must not put a frame back on a wall without fresh metadata
        // and image checks. The seasonal shows (2.19.0) may borrow from Yale, but
        // only from the bundled 24-piece index that carries both; SMK and the
        // Smithsonian still have no bundled index to borrow from.
        val ids = collections.all.flatMap { it.works }.map { it.id }
        for (prefix in listOf("smk-", "si-")) {
            assertTrue(
                "stale source $prefix still hangs in an exhibition",
                ids.none { it.startsWith(prefix) }
            )
        }
        val yaleBundled = Json.parseToJsonElement(File("src/main/assets/yale_24.json").readText())
            .jsonArray.map { "yale-" + it.jsonObject["id"]!!.jsonPrimitive.content }.toSet()
        for (id in ids.filter { it.startsWith("yale-") }) {
            assertTrue("yale work $id is not in the bundled index", id in yaleBundled)
        }
    }

    @Test
    fun aShowBorrowingCopyrightWorksDoesNotCallItselfOpenAccess() {
        val borrowed = collections.all.first { show -> show.works.any { it.id.startsWith("pushkin-") } }
        assertFalse(exhibitionCredit(borrowed).contains("开放馆藏"))

        val openOnly = collections.all.first { show -> show.works.all { Museums.isOpenAccess(it.id) } }
        assertTrue(exhibitionCredit(openOnly).contains("开放馆藏"))
    }
}
