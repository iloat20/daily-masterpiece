package com.dailymasterpiece.app
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.repo.Quality
import org.junit.Assert.*
import org.junit.Test
class CommonsImageTest {
    val orig = "https://upload.wikimedia.org/wikipedia/commons/c/ce/Wheat-Field-with-Cypresses-%281889%29-Vincent-van-Gogh-Met.jpg"
    @Test fun extractsFileName() { assertEquals("Wheat-Field-with-Cypresses-%281889%29-Vincent-van-Gogh-Met.jpg", CommonsImage.fileName(orig)) }
    @Test fun displayUsesFilePath() { assertTrue(CommonsImage.displayUrl(orig, 1080).startsWith("https://commons.wikimedia.org/wiki/Special:FilePath/")); assertTrue(CommonsImage.displayUrl(orig,1080).endsWith("width=1080")) }
    @Test fun originalQualityReturnsOriginal() { assertEquals(orig, CommonsImage.downloadUrl(orig, Quality.ORIGINAL)) }
    @Test fun smallQualityUsesWidth() { assertTrue(CommonsImage.downloadUrl(orig, Quality.SMALL).endsWith("width=800")) }

    private val cdn = "https://openaccess-cdn.clevelandart.org/1915.534/1915.534_web.jpg"
    private val cdnPrint = "https://openaccess-cdn.clevelandart.org/1915.534/1915.534_print.jpg"

    @Test fun cdnDisplayUrlIsAlreadyDisplayReady() {
        assertEquals(cdn, CommonsImage.displayUrl(cdn, 800))
        assertFalse(CommonsImage.displayUrl(cdn, 800).contains("Special:FilePath"))
    }
    @Test fun cdnHighResDerivesPrintUrl() {
        assertEquals(cdnPrint, CommonsImage.highResUrl(cdn))
        assertEquals(cdnPrint, CommonsImage.downloadUrl(cdn, Quality.ORIGINAL))
        assertEquals(cdnPrint, CommonsImage.downloadUrl(cdn, Quality.LARGE))
    }
    @Test fun cdnSmallQualityKeepsWebUrl() { assertEquals(cdn, CommonsImage.downloadUrl(cdn, Quality.SMALL)) }
    @Test fun commonsUrlIsNeverRewrittenToPrint() {
        assertEquals(orig, CommonsImage.highResUrl(orig))
        assertTrue(CommonsImage.isCommonsUrl(orig))
        assertFalse(CommonsImage.isCommonsUrl(cdn))
    }

    private val iiif = "https://framemark.vam.ac.uk/collections/2006AH1604/full/!800,800/0/default.jpg"
    private val iiifHigh = "https://framemark.vam.ac.uk/collections/2006AH1604/full/!2400,2400/0/default.jpg"

    @Test fun iiifDisplayUrlIsAlreadySized() { assertEquals(iiif, CommonsImage.displayUrl(iiif, 800)) }
    @Test fun iiifHighResDerives2400() {
        assertTrue(CommonsImage.isIiifUrl(iiif))
        assertEquals(iiifHigh, CommonsImage.highResUrl(iiif))
        assertEquals(iiifHigh, CommonsImage.downloadUrl(iiif, Quality.ORIGINAL))
        assertEquals(iiifHigh, CommonsImage.downloadUrl(iiif, Quality.LARGE))
    }
    @Test fun iiifSmallQualityKeeps800() { assertEquals(iiif, CommonsImage.downloadUrl(iiif, Quality.SMALL)) }

    private val rijks = "https://iiif.micr.io/KMFvF/full/!800,800/0/default.jpg"
    private val rijksHigh = "https://iiif.micr.io/KMFvF/full/!2400,2400/0/default.jpg"

    @Test fun rijksIiifIsRecognisedAndUpgraded() {
        assertTrue(CommonsImage.isIiifUrl(rijks))
        assertEquals(rijksHigh, CommonsImage.highResUrl(rijks))
        assertEquals(rijksHigh, CommonsImage.downloadUrl(rijks, Quality.ORIGINAL))
    }
    @Test fun rijksDisplayKeeps800() { assertEquals(rijks, CommonsImage.displayUrl(rijks, 800)) }

    private val getty = "https://media.getty.edu/iiif/image/5388c6b9-a0e9-4c0c-96b7-f5f087a29af9/full/!800,800/0/default.jpg"

    @Test fun gettyIiifIsRecognisedAndUpgraded() {
        assertTrue(CommonsImage.isIiifUrl(getty))
        assertTrue(CommonsImage.highResUrl(getty).contains("/full/!2400,2400/"))
        assertEquals(getty, CommonsImage.displayUrl(getty, 800))
    }

    private val nga = "https://api.nga.gov/iiif/7b1f4c4e-2f0e-4e29-9d7f-8a2c9b6f0d31/full/!800,800/0/default.jpg"

    @Test fun ngaIiifIsRecognisedAndUpgraded() {
        assertTrue(CommonsImage.isIiifUrl(nga))
        assertTrue(CommonsImage.highResUrl(nga).endsWith("/full/!2400,2400/0/default.jpg"))
        assertEquals(nga, CommonsImage.displayUrl(nga, 800))
    }

    private val rijksMax = "https://iiif.micr.io/KMFvF/full/max/0/default.jpg"

    @Test fun viewerUrlCapsEveryImageFamily() {
        // Commons: the master can be tens of megabytes, so ask FilePath for a width.
        assertTrue(CommonsImage.viewerUrl(orig, 2048).endsWith("width=2048"))
        // IIIF: replace whatever region the stored URL carries, including `max`.
        assertTrue(CommonsImage.viewerUrl(iiif, 2048).endsWith("/full/!2048,2048/0/default.jpg"))
        assertTrue(CommonsImage.viewerUrl(getty, 2048).contains("/full/!2048,2048/"))
        assertTrue(CommonsImage.viewerUrl(rijksMax, 2048).contains("/full/!2048,2048/"))
        // Cleveland has no IIIF; the viewer keeps the ~1600px web derivative
        // instead of pulling the multi-megabyte print master.
        assertEquals(cdn, CommonsImage.viewerUrl(cdn, 2048))
    }

    @Test fun viewerUrlNeverStacksTwoSizeSegments() {
        val once = CommonsImage.viewerUrl(iiif, 2048)
        assertEquals(once, CommonsImage.viewerUrl(once, 2048))
    }

    private val si = "https://ids.si.edu/ids/deliveryService?id=SAAM-1909.7.35_1"

    @Test fun smithsonianSizesComeFromTheMaxParam() {
        assertEquals("$si&max=1080", CommonsImage.sizedUrl(si, 1080))
        assertEquals("$si&max=2048", CommonsImage.viewerUrl(si, 2048))
        assertEquals("$si&max=2400", CommonsImage.highResUrl(si))
        // A stored URL already carrying a max is rewritten, never doubled.
        assertEquals("$si&max=1080", CommonsImage.sizedUrl("$si&max=800", 1080))
    }
}
