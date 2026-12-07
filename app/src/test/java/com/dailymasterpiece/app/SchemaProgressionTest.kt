package com.dailymasterpiece.app

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * JVM-side guard for the exported v1 -> v2 schema progression.
 *
 * IMPORTANT — what this file is and is not:
 * `1.json` here is a **rebuilt** v1 schema produced from the current
 * entities; its `identityHash` is a 32-zero placeholder, NOT the hash of the
 * original v1 database that ever shipped to a real device. This test guards
 * the structural relationship between the two exported files — which tables
 * each version contains and whether shared tables kept the same DDL — it
 * does NOT assert the physical structure of a real device's historical
 * database.
 *
 * What it protects against: someone later alters an old table in v2 (or in
 * the v1 entities) without writing a migration AND without updating
 * `1.json`. Between the two exports the only allowed change is the addition
 * of the `favorites` table; any shared table whose `createSql` drifts makes
 * this test go red immediately, signalling "either add the migration, or
 * sync `1.json`".
 *
 * Complementary to `MigrationSqlTest`, which keeps the migration DDL itself
 * honest against the v2 `favorites` createSql.
 */
class SchemaProgressionTest {

    private val repoRoot: File =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "app/schemas").isDirectory }
            ?: error("cannot locate repository root from ${File("").absolutePath}")

    private val schemaDir = File(
        repoRoot,
        "app/schemas/com.dailymasterpiece.app.data.db.AppDatabase"
    )

    private data class Schema(val version: Long, val tables: Map<String, String>)

    private fun loadSchema(fileName: String): Schema {
        val database =
            Json.parseToJsonElement(File(schemaDir, fileName).readText()).jsonObject["database"]!!
                .jsonObject
        val version = database["version"]!!.jsonPrimitive.content.toLong()
        val tables = database["entities"]!!.jsonArray.associate { entity ->
            entity.jsonObject["tableName"]!!.jsonPrimitive.content to
                entity.jsonObject["createSql"]!!.jsonPrimitive.content
        }
        return Schema(version, tables)
    }

    private val v1 = loadSchema("1.json")
    private val v2 = loadSchema("2.json")

    @Test
    fun exportedVersionsAreOneAndTwo() {
        assertEquals("1.json must export version 1", 1L, v1.version)
        assertEquals("2.json must export version 2", 2L, v2.version)
    }

    @Test
    fun onlyFavoritesIsAddedBetweenTheTwoExports() {
        val added = v2.tables.keys - v1.tables.keys
        val removed = v1.tables.keys - v2.tables.keys
        assertEquals("v1 -> v2 may only add the favorites table", setOf("favorites"), added)
        assertTrue("v1 -> v2 must not drop any old table: $removed", removed.isEmpty())
    }

    @Test
    fun favoritesExistsOnlyInV2() {
        assertTrue("favorites must not be exported in 1.json", "favorites" !in v1.tables)
        assertTrue("favorites must exist in 2.json", "favorites" in v2.tables)
    }

    @Test
    fun sharedTablesKeepIdenticalCreateSql() {
        for (table in v1.tables.keys.intersect(v2.tables.keys)) {
            assertEquals(
                "shared table `$table` createSql drifted between 1.json and 2.json " +
                    "(either add a migration, or sync 1.json)",
                normalize(v1.tables.getValue(table)),
                normalize(v2.tables.getValue(table))
            )
        }
    }

    /** Collapse whitespace, drop backtick/quote style, compare case-insensitively. */
    private fun normalize(sql: String): String =
        sql.replace("`", "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
}
