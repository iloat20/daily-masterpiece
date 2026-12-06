package com.dailymasterpiece.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Keeps the agent contract from growing back into an architecture novel.
 * If a rule becomes executable, delete it here and add a test instead.
 */
class AgentDocsContractTest {
    private val repoRoot: File =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "AGENT.md").isFile }
            ?: error("cannot locate repository root from ${File("").absolutePath}")

    private val agent: String = File(repoRoot, "AGENT.md").readText()
    private val invariants: String = File(repoRoot, "docs/agent/INVARIANTS.md").readText()

    @Test
    fun rootContractStaysSmallAndPointsToInvariants() {
        assertTrue("AGENT.md grew past 4 KB", agent.toByteArray().size <= 4096)
        assertTrue("AGENT.md has too many rules", agent.lineSequence().count { it.startsWith("- ") } <= 12)
        assertTrue("AGENT.md must point at INVARIANTS", "docs/agent/INVARIANTS.md" in agent)
        assertFalse("AGENT.md hardcodes a test count", Regex("""\b\d{3}\s*(项单测|tests?)""").containsMatchIn(agent))
        val alias = File(repoRoot, "AGENTS.md")
        assertTrue("AGENTS.md alias is missing", alias.isFile)
        assertTrue("AGENTS.md must stay a tiny alias", alias.readText().toByteArray().size <= 256)
        assertTrue("AGENTS.md must point at AGENT.md", "AGENT.md" in alias.readText())
    }

    @Test
    fun invariantsStayShortAndNumbered() {
        assertTrue("INVARIANTS.md grew past 12 KB", invariants.toByteArray().size <= 12000)
        val ids = Regex("""^- INV-\d{3}\b""", RegexOption.MULTILINE).findAll(invariants).count()
        assertTrue("expected at least 8 numbered invariants, found $ids", ids >= 8)
        val strayBullets = invariants.lineSequence()
            .filter { it.startsWith("- ") }
            .filterNot { it.matches(Regex("""- INV-\d{3}\b.*""")) }
            .toList()
        assertTrue("every invariant bullet needs an INV id: $strayBullets", strayBullets.isEmpty())
    }

    @Test
    fun normativeTextDoesNotRestateImplementationSymbols() {
        val forbidden = listOf(
            "PaintingMount",
            "HANDSCROLL_ASPECT",
            "WidgetImageStore",
            "SOURCE_PX",
            "compileSdk",
            "targetSdk",
            "versionCode",
            "NetModule",
        )
        val hits = forbidden.filter { it in agent || it in invariants }
        assertTrue("move implementation details back to code/tests: $hits", hits.isEmpty())
    }
}
