package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.AppDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * JVM-side guard for the v1 -> v2 migration DDL.
 *
 * The instrumentation `MigrationTest` needs a connected device/emulator and
 * cannot run locally. This test runs on the JVM and keeps the migration SQL
 * honest: it parses the exported v2 schema (`2.json`), reads the `favorites`
 * entity's `createSql`, substitutes the table-name placeholder, and compares it
 * (normalized) against [AppDatabase.MIGRATION_1_2_SQL]. If anyone later changes
 * the migration SQL without syncing the schema (or vice versa), this test turns
 * red immediately.
 */
class MigrationSqlTest {

    private val repoRoot: File =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "app/schemas").isDirectory }
            ?: error("cannot locate repository root from ${File("").absolutePath}")

    private val schemaFile = File(
        repoRoot,
        "app/schemas/com.dailymasterpiece.app.data.db.AppDatabase/2.json"
    )

    @Test
    fun migrationSqlMatchesV2FavoritesCreateSql() {
        val root = Json.parseToJsonElement(schemaFile.readText()).jsonObject
        val favorites = root["database"]!!.jsonObject["entities"]!!.jsonArray
            .first { it.jsonObject["tableName"]!!.jsonPrimitive.content == "favorites" }
        val schemaCreateSql = favorites.jsonObject["createSql"]!!.jsonPrimitive.content
            .replace("\${TABLE_NAME}", "favorites")

        assertEquals(
            "migration DDL must match the exported v2 favorites schema",
            normalize(schemaCreateSql),
            normalize(AppDatabase.MIGRATION_1_2_SQL)
        )
    }

    /** Collapse whitespace, drop backtick/quote style, compare case-insensitively. */
    private fun normalize(sql: String): String =
        sql.replace("`", "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
}
