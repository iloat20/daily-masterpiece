package com.dailymasterpiece.app
import com.dailymasterpiece.app.data.content.ContentRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
private fun part(name: String, sha: String = "0".repeat(64)) =
    """{"url":"https://example.test/$name","sha256":"$sha","bytes":12}"""
private fun manifest(version: Long = 1_800_000_000_000L, sha: String = "0".repeat(64)) =
    """{"version":$version,"generated":"2027-01-01","paintings":${part("p", sha)},"poems":${part("q", sha)},"exhibitions":${part("e", sha)}}"""
private fun painting(i: Int) = """{"id":$i,"title":"t$i","image":"https://example.test/$i.jpg"}"""
private fun room(month: Int, works: Int = 8) =
    """{"id":"r$month","month":$month,"title":"展：副题","note":"note note note","tagline":"短句","credit":"3 家馆藏","works":[${(0 until works).joinToString(",") { """{"id":"w$month-$it","title":"w","artist":"a","image":"https://example.test/w.jpg","category":"油画","year":1900}""" }}]}"""
class ContentRulesTest {
    @Test
    fun aManifestNeedsHttpsAndFullLengthChecksums() {
        assertNotNull(ContentRules.parseManifest(manifest()))
        assertNull("http is refused", ContentRules.parseManifest(manifest().replace("https://", "http://")))
        assertNull("short sha is refused", ContentRules.parseManifest(manifest(sha = "abc")))
        assertNull("an old version number is refused", ContentRules.parseManifest(manifest(version = 20L)))
    }
    @Test
    fun aMirroredManifestMayNameFilesInsteadOfAbsoluteUrls() {
        val relative = manifest().replace("\"url\":\"https://example.test/", "\"path\":\"")
        assertNotNull("relative parts are allowed so any mirror can serve them", ContentRules.parseManifest(relative))
    }
    @Test
    fun paintingsNeedIdsTitlesAndHttpsImages() {
        val ok = (0 until 330).joinToString(",", "[", "]") { painting(it) }
        assertTrue(ContentRules.checkPaintings(ok))
        assertFalse("a short year is not a year", ContentRules.checkPaintings((0 until 300).joinToString(",", "[", "]") { painting(it) }))
        assertFalse(
            "an http image is refused",
            ContentRules.checkPaintings(ok.replaceFirst("https://", "http://"))
        )
    }
    @Test
    fun poemsNeedIndexesOnly() {
        val ok = (0 until 330).joinToString(",", "[", "]") { """{"id":$it,"pairIndex":$it,"line":"l"}""" }
        assertTrue(ContentRules.checkPoems(ok))
        assertFalse(ContentRules.checkPoems("""[{"line":"no index"}]"""))
    }
    @Test
    fun aYearNeedsTwelveMonthsAndNonEmptyRooms() {
        assertTrue(ContentRules.checkExhibitions((1..12).joinToString(",", "[", "]") { room(it) }))
        assertFalse("eleven rooms are not a year", ContentRules.checkExhibitions((1..11).joinToString(",", "[", "]") { room(it) }))
        assertFalse("an empty room is not a hang", ContentRules.checkExhibitions((1..12).joinToString(",", "[", "]") { room(it, works = 0) }))
        assertFalse("a title without subject is refused", ContentRules.checkExhibitions((1..12).joinToString(",", "[", "]") { room(it).replace("展：副题", "展") }))
    }
    @Test
    fun checksumsAreStable() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ContentRules.sha256("abc".toByteArray())
        )
    }
}
