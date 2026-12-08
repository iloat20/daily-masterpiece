package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.content.ContentEdition
import com.dailymasterpiece.app.data.content.ContentManifest
import com.dailymasterpiece.app.data.content.ContentPart
import com.dailymasterpiece.app.data.content.EditionInstallPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 一次内容检查可能同时带来好几年：已经装过的年份不能白下，装过更旧版本的
 * 要升上来，装过更新版本的不能被一次旧镜像拉回去。
 */
class EditionInstallPlanTest {
    private val sha = "b".repeat(64)

    private fun part(path: String) = ContentPart(url = "https://example.com/$path", sha256 = sha, path = path)

    private fun edition(year: Int, version: Long) =
        ContentEdition(year, version, part("editions/$year/paintings.json"), part("editions/$year/poems.json"))

    private fun manifest(vararg editions: ContentEdition) = ContentManifest(
        version = 1700000000000L,
        paintings = part("paintings.json"),
        poems = part("poems.json"),
        exhibitions = part("exhibitions.json"),
        editions = editions.toList()
    )

    @Test
    fun aMissingYearIsAlwaysPlanned() {
        val plan = EditionInstallPlan.plan(manifest(edition(2027, 1L)), emptyMap())
        assertEquals(listOf(2027), plan.map { it.year })
    }

    @Test
    fun aNewerVersionReplacesTheSameYear() {
        val plan = EditionInstallPlan.plan(manifest(edition(2027, 2L)), mapOf(2027 to 1L))
        assertEquals(listOf(2027), plan.map { it.year })
    }

    @Test
    fun theSameVersionIsNotReinstalled() {
        val plan = EditionInstallPlan.plan(manifest(edition(2027, 7L)), mapOf(2027 to 7L))
        assertTrue(plan.isEmpty())
    }

    @Test
    fun anOlderVersionNeverDowngrades() {
        val plan = EditionInstallPlan.plan(manifest(edition(2027, 3L)), mapOf(2027 to 9L))
        assertTrue(plan.isEmpty())
    }

    @Test
    fun eachYearIsDecidedOnItsOwn() {
        val plan = EditionInstallPlan.plan(
            manifest(edition(2026, 5L), edition(2027, 4L)),
            mapOf(2026 to 5L, 2027 to 3L)
        )
        assertEquals(listOf(2027), plan.map { it.year })
    }
}
