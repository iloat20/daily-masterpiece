package com.dailymasterpiece.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Architecture rules that used to live in prose. The checks are intentionally
 * narrower than the old architecture report: they describe the boundaries the
 * code actually keeps, so a failure is always actionable.
 */
class ArchitectureBoundaryTest {
    private val sourceRoot: File =
        listOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory }
            ?: error("cannot locate app/src/main/java from ${File("").absolutePath}")

    private fun kotlinFiles(packagePrefix: String): List<File> =
        sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { packageOf(it).startsWith(packagePrefix) }
            .toList()

    private fun packageOf(file: File): String =
        file.relativeTo(sourceRoot).invariantSeparatorsPath
            .removeSuffix(".kt")
            .replace('/', '.')

    private fun importsOf(file: File): List<String> =
        file.readLines()
            .asSequence()
            .map { it.trim() }
            .filter { it.startsWith("import ") }
            .map { it.removePrefix("import ").substringBefore(" as ").trim() }
            .toList()

    private fun assertNoImport(
        packagePrefix: String,
        description: String,
        forbidden: (String) -> Boolean,
    ) {
        val violations = kotlinFiles(packagePrefix).flatMap { file ->
            importsOf(file)
                .filter(forbidden)
                .map { "${file.relativeTo(sourceRoot).invariantSeparatorsPath}: $it" }
        }
        assertTrue("$description\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun uiDoesNotReachIntoPersistenceOrNetworkModules() {
        assertNoImport("com.dailymasterpiece.app.ui.", "UI must go through repositories") { imported ->
            imported.startsWith("com.dailymasterpiece.app.data.net.") ||
                imported == "com.dailymasterpiece.app.data.db.AppDatabase" ||
                (imported.startsWith("com.dailymasterpiece.app.data.db.") && imported.endsWith("Dao")) ||
                imported == "android.content.SharedPreferences"
        }
    }

    @Test
    fun dataDoesNotDependOnUi() {
        assertNoImport("com.dailymasterpiece.app.data.", "data must not depend on UI") {
            it.startsWith("com.dailymasterpiece.app.ui.")
        }
    }

    @Test
    fun domainDoesNotDependOnAndroidOrUi() {
        assertNoImport("com.dailymasterpiece.app.domain.", "domain must stay Android-free") {
            it.startsWith("android.") || it.startsWith("androidx.")
        }
        assertNoImport("com.dailymasterpiece.app.domain.", "domain must not depend on UI") {
            it.startsWith("com.dailymasterpiece.app.ui.")
        }
    }

    @Test
    fun widgetDoesNotDependOnUi() {
        assertNoImport("com.dailymasterpiece.app.widget.", "widget must not depend on UI") {
            it.startsWith("com.dailymasterpiece.app.ui.")
        }
    }
}
