package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.content.ContentFlags
import com.dailymasterpiece.app.data.content.ContentRules
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 远端开关的口径：清单里写什么就听什么，写错、没写、写成未知键都不改变行为。
 * 这是“灰度开关”能安全上线的前提——发布方的一次笔误不该让手机上的自愈停摆。
 */
class ContentFlagsTest {
    private val sha = "a".repeat(64)

    private fun manifest(flags: String?): String {
        val parts = listOf("paintings", "poems", "exhibitions")
            .joinToString(",") { "\"$it\":{\"sha256\":\"$sha\",\"bytes\":1,\"path\":\"$it.json\"}" }
        val flagsPart = if (flags == null) "" else ",\"flags\":$flags"
        return "{\"version\":1796692805041,\"generated\":\"2026-12-08\",$parts$flagsPart}"
    }

    @Test
    fun aManifestWithoutFlagsKeepsEveryDefault() {
        val parsed = ContentRules.parseManifest(manifest(null))!!
        assertTrue(parsed.flags.isEmpty())
        assertTrue(ContentFlags.on(parsed.flags, ContentFlags.WIDGET_AUTO_HEAL))
        assertTrue(ContentFlags.on(parsed.flags, ContentFlags.WIDGET_TRACE))
    }

    @Test
    fun aKillSwitchIsHonoured() {
        val parsed = ContentRules.parseManifest(
            manifest("""{"widget.auto_heal":"0"}""")
        )!!
        assertFalse(ContentFlags.on(parsed.flags, ContentFlags.WIDGET_AUTO_HEAL))
        assertTrue("other flags keep their default", ContentFlags.on(parsed.flags, ContentFlags.WIDGET_TRACE))
    }

    @Test
    fun falseSpellingsAreUnderstood() {
        listOf("off", "false", "no", " 0 ").forEach { value ->
            val parsed = ContentRules.parseManifest(manifest("""{"widget.auto_heal":"$value"}"""))!!
            assertFalse("$value should disable", ContentFlags.on(parsed.flags, ContentFlags.WIDGET_AUTO_HEAL))
        }
        listOf("on", "true", "yes", "1").forEach { value ->
            val parsed = ContentRules.parseManifest(manifest("""{"widget.auto_heal":"$value"}"""))!!
            assertTrue("$value should enable", ContentFlags.on(parsed.flags, ContentFlags.WIDGET_AUTO_HEAL))
        }
    }

    @Test
    fun anUnknownKeyOrValueChangesNothing() {
        val parsed = ContentRules.parseManifest(
            manifest("""{"widget.auto_heal":"maybe"}""")
        )!!
        assertTrue(ContentFlags.on(parsed.flags, ContentFlags.WIDGET_AUTO_HEAL))
        assertTrue(ContentFlags.on(parsed.flags, "widget.unknown"))
    }

    @Test
    fun aBadManifestIsStillRefusedWhole() {
        assertNull(ContentRules.parseManifest(manifest(null).replace("1796692805041", "1")))
    }
}
