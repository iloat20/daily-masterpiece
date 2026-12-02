package com.dailymasterpiece.app
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.repo.Quality
import com.dailymasterpiece.app.widget.WidgetImageStore
import org.junit.Assert.*
import org.junit.Test
class CommonsImageTest {
    val orig = "https://upload.wikimedia.org/wikipedia/commons/c/ce/Wheat-Field-with-Cypresses-%281889%29-Vincent-van-Gogh-Met.jpg"
    @Test fun extractsFileName() { assertEquals("Wheat-Field-with-Cypresses-%281889%29-Vincent-van-Gogh-Met.jpg", CommonsImage.fileName(orig)) }
    @Test fun displayUsesCdnThumbnailDirectly() {
        val url = CommonsImage.displayUrl(orig, 1080)
        // commons.wikimedia.org/wiki/Special:FilePath is a 302 to this CDN,
        // and the Commons site is blocked on networks where the CDN is not.
        assertTrue(url.startsWith("https://upload.wikimedia.org/wikipedia/commons/thumb/c/ce/"))
        assertTrue(url.endsWith("/1280px-Wheat-Field-with-Cypresses-%281889%29-Vincent-van-Gogh-Met.jpg"))
        assertFalse(url.contains("commons.wikimedia.org"))
    }
    @Test fun commonsWidthRoundsToPregeneratedTier() {
        assertTrue(CommonsImage.displayUrl(orig, 600).contains("/640px-"))
        assertTrue(CommonsImage.displayUrl(orig, 2048).contains("/2048px-"))
        assertTrue(CommonsImage.displayUrl(orig, 9999).contains("/2048px-"))
    }
    @Test fun commonsThumbnailIsIdempotent() {
        val once = CommonsImage.displayUrl(orig, 800)
        assertEquals(once, CommonsImage.displayUrl(once, 800))
    }
    @Test fun nonRasterCommonsFallsBackToFilePath() {
        val svg = "https://upload.wikimedia.org/wikipedia/commons/a/a5/Some_diagram.svg"
        assertTrue(CommonsImage.displayUrl(svg, 600).startsWith("https://commons.wikimedia.org/wiki/Special:FilePath/"))
    }
    @Test fun commonsCandidatesTryCdnThenFilePathThenOriginal() {
        val list = CommonsImage.candidates(orig, 600)
        assertEquals(3, list.size)
        assertTrue(list[0].contains("/wikipedia/commons/thumb/"))
        assertTrue(list[1].startsWith("https://commons.wikimedia.org/wiki/Special:FilePath/"))
        assertEquals(orig, list[2])
        assertEquals(1, CommonsImage.candidates("https://openaccess-cdn.clevelandart.org/1/1_web.jpg", 600).size)
    }
    @Test fun originalQualityReturnsOriginal() { assertEquals(orig, CommonsImage.downloadUrl(orig, Quality.ORIGINAL)) }
    @Test fun smallQualityUsesWidth() { assertTrue(CommonsImage.downloadUrl(orig, Quality.SMALL).contains("/800px-")) }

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
    private val iiifHigh = "https://framemark.vam.ac.uk/collections/2006AH1604/full/max/0/default.jpg"

    @Test fun iiifDisplayUrlIsAlreadySized() { assertEquals(iiif, CommonsImage.displayUrl(iiif, 800)) }
    @Test fun iiifHighResAsksForTheWholeFile() {
        assertTrue(CommonsImage.isIiifUrl(iiif))
        assertEquals(iiifHigh, CommonsImage.highResUrl(iiif))
        assertEquals(iiifHigh, CommonsImage.downloadUrl(iiif, Quality.ORIGINAL))
        assertEquals(iiifHigh, CommonsImage.downloadUrl(iiif, Quality.LARGE))
    }
    @Test fun iiifSmallQualityKeeps800() { assertEquals(iiif, CommonsImage.downloadUrl(iiif, Quality.SMALL)) }

    private val rijks = "https://iiif.micr.io/KMFvF/full/!800,800/0/default.jpg"
    private val rijksHigh = "https://iiif.micr.io/KMFvF/full/max/0/default.jpg"

    @Test fun rijksIiifIsRecognisedAndUpgraded() {
        assertTrue(CommonsImage.isIiifUrl(rijks))
        assertEquals(rijksHigh, CommonsImage.highResUrl(rijks))
        assertEquals(rijksHigh, CommonsImage.downloadUrl(rijks, Quality.ORIGINAL))
    }
    @Test fun rijksDisplayKeeps800() { assertEquals(rijks, CommonsImage.displayUrl(rijks, 800)) }

    private val getty = "https://media.getty.edu/iiif/image/5388c6b9-a0e9-4c0c-96b7-f5f087a29af9/full/!800,800/0/default.jpg"

    @Test fun gettyDownloadAsksForNativeSize() {
        assertTrue(CommonsImage.isIiifUrl(getty))
        // Getty answers 400 for any box larger than the source (one archive
        // scan is 1024px wide), so the download asks for `max` instead.
        assertTrue(CommonsImage.highResUrl(getty).endsWith("/full/max/0/default.jpg"))
        assertEquals(getty, CommonsImage.displayUrl(getty, 800))
    }

    @Test fun gettyScreenRequestIsCappedAndKeepsTheStoredVariantAsFallback() {
        // A 1080px wall request must not ask Getty for more than the archive
        // cap; the stored 800px URL is the guaranteed fallback for scans that
        // are smaller than 1024.
        assertTrue(CommonsImage.sizedUrl(getty, 1080).endsWith("/full/!1024,1024/0/default.jpg"))
        assertTrue(CommonsImage.viewerUrl(getty, 2048).endsWith("/full/!1024,1024/0/default.jpg"))
        assertEquals(
            listOf(
                getty.replace("/!800,800/", "/!1024,1024/"),
                getty
            ),
            CommonsImage.candidates(getty, 1080)
        )
    }

    private val metApi = "https://collectionapi.metmuseum.org/api/collection/v1/iiif/436535/main-image"

    @Test fun metApiImageIsHandedBackUntouched() {
        // Not IIIF: no size segment, and any query string makes it answer 500,
        // so every helper must pass the url through as stored.
        assertTrue(CommonsImage.isMetApiUrl(metApi))
        assertFalse(CommonsImage.isIiifUrl(metApi))
        assertEquals(metApi, CommonsImage.displayUrl(metApi, 800))
        assertEquals(metApi, CommonsImage.sizedUrl(metApi, 640))
        assertEquals(metApi, CommonsImage.highResUrl(metApi))
        assertEquals(listOf(metApi), CommonsImage.candidates(metApi, 800))
    }

    private val smk = "https://iip.smk.dk/iiif/jp2/9k41zj67j_kksgb22290.tif.jp2/full/!800,800/0/default.jpg"

    @Test fun smkMovesToTheThumbnailGateway() {
        // The main IIP host accepts the connection then goes silent from this
        // network; the thumb gateway serves the same identifier at any size.
        assertTrue(CommonsImage.isSmkUrl(smk))
        val display = CommonsImage.displayUrl(smk, 800)
        assertTrue(display.startsWith("https://iip-thumb.smk.dk/"))
        assertTrue(display.endsWith("/full/!800,800/0/default.jpg"))
        assertTrue(CommonsImage.sizedUrl(smk, 640).endsWith("/full/!640,640/0/default.jpg"))
        val high = CommonsImage.highResUrl(smk)
        assertTrue(high.startsWith("https://iip-thumb.smk.dk/"))
        // The gateway answers `max` as well, so the download is the whole jp2.
        assertTrue(high.endsWith("/full/max/0/default.jpg"))
        // An already rewritten url must not be touched twice.
        assertEquals(display, CommonsImage.displayUrl(display, 800))
        assertEquals(high, CommonsImage.highResUrl(high))
    }

    private val nga = "https://api.nga.gov/iiif/7b1f4c4e-2f0e-4e29-9d7f-8a2c9b6f0d31/full/!800,800/0/default.jpg"

    @Test fun ngaIiifIsRecognisedAndUpgraded() {
        assertTrue(CommonsImage.isIiifUrl(nga))
        assertTrue(CommonsImage.highResUrl(nga).endsWith("/full/max/0/default.jpg"))
        assertEquals(nga, CommonsImage.displayUrl(nga, 800))
    }

    private val rijksMax = "https://iiif.micr.io/KMFvF/full/max/0/default.jpg"

    @Test fun viewerUrlCapsEveryImageFamily() {
        // Commons: the master can be tens of megabytes, so ask the CDN for a width.
        assertTrue(CommonsImage.viewerUrl(orig, 2048).contains("/2048px-"))
        // IIIF: replace whatever region the stored URL carries, including `max`.
        assertTrue(CommonsImage.viewerUrl(iiif, 2048).endsWith("/full/!2048,2048/0/default.jpg"))
        assertTrue(CommonsImage.viewerUrl(getty, 2048).contains("/full/!1024,1024/"))
        assertTrue(CommonsImage.viewerUrl(rijksMax, 2048).contains("/full/!2048,2048/"))
        // Cleveland has no IIIF; the viewer keeps the ~1600px web derivative
        // instead of pulling the multi-megabyte print master.
        assertEquals(cdn, CommonsImage.viewerUrl(cdn, 2048))
    }

    @Test fun viewerUrlNeverStacksTwoSizeSegments() {
        val once = CommonsImage.viewerUrl(iiif, 2048)
        assertEquals(once, CommonsImage.viewerUrl(once, 2048))
    }

    private val dpmCos = "https://shuziwenwu-1259446244.cos.ap-beijing.myqcloud.com/relic/2018620726384656384/61597e4abfcf46e9bb9c9d96d649645a.png?imageMogr2/thumbnail/800x/format/jpg"

    @Test fun dpmCosUrlDropsTheResizerForTheOriginal() {
        // The picks point at the COS bucket, not the old digicol host. The stored
        // object is a PNG master and the query is exactly what shrinks it to
        // 800px, so the download has to drop the whole query.
        assertTrue(CommonsImage.isDpmUrl(dpmCos))
        assertTrue(CommonsImage.downloadUrl(dpmCos, Quality.ORIGINAL).endsWith(".png"))
        assertEquals(dpmCos.substringBefore('?'), CommonsImage.downloadUrl(dpmCos, Quality.ORIGINAL))
        // The screen still asks the bucket for a bounded width.
        assertTrue(CommonsImage.sizedUrl(dpmCos, 1080).endsWith("?imageMogr2/thumbnail/1080x/format/jpg"))
    }

    private val si = "https://ids.si.edu/ids/deliveryService?id=SAAM-1909.7.35_1"

    @Test fun smithsonianSizesComeFromTheMaxParam() {
        assertEquals("$si&max=1080", CommonsImage.sizedUrl(si, 1080))
        assertEquals("$si&max=2048", CommonsImage.viewerUrl(si, 2048))
        assertEquals("$si&max=2400", CommonsImage.highResUrl(si))
        // A stored URL already carrying a max is rewritten, never doubled.
        assertEquals("$si&max=1080", CommonsImage.sizedUrl("$si&max=800", 1080))
    }

    @Test fun widgetCandidatesGiveMuseumHostsAFallbackToo() {
        // `candidates` only widens for Commons, and no row in the daily seed
        // uses that host: an NGA day used to have exactly one url to try. The
        // widget's chain therefore has to widen the museum hosts itself —
        // bounded box, the stored display variant, then a smaller box.
        val nga = "https://api.nga.gov/iiif/60f57752-0e44-477c-94e7-18cbf3a7d80f/full/!800,800/0/default.jpg"
        assertEquals(
            listOf(
                "https://api.nga.gov/iiif/60f57752-0e44-477c-94e7-18cbf3a7d80f/full/!1000,1000/0/default.jpg",
                "https://api.nga.gov/iiif/60f57752-0e44-477c-94e7-18cbf3a7d80f/full/!640,640/0/default.jpg",
                "https://api.nga.gov/iiif/60f57752-0e44-477c-94e7-18cbf3a7d80f/full/!500,500/0/default.jpg"
            ),
            CommonsImage.widgetCandidates(nga, 1000)
        )
        assertEquals(
            CommonsImage.candidates(orig, 1000),
            CommonsImage.widgetCandidates(orig, 1000)
        )
        // Met's endpoint rejects a query string with a 500 and Cleveland's `_web`
        // file has no size syntax, so both keep only the url they were given.
        assertEquals(listOf(metApi), CommonsImage.widgetCandidates(metApi, 1000))
        assertEquals(listOf(cdn), CommonsImage.widgetCandidates(cdn, 1000))
    }

    @Test fun widgetAsksForItsOwnWidthFirst() {
        // The widget's source width is 800, and that is exactly the variant the
        // NGA rows already store: the first request must be the stored url
        // itself, not a second render of the same pixels, and the fallbacks must
        // shrink rather than grow. 640 is deliberately not 800/2: a 400px
        // rendition on a 748px photo area reads visibly soft, so the middle
        // step exists for hosts that are too slow at 800 but still can render.
        val nga = "https://api.nga.gov/iiif/60f57752-0e44-477c-94e7-18cbf3a7d80f/full/!800,800/0/default.jpg"
        assertEquals(800, WidgetImageStore.SOURCE_PX)
        assertEquals(
            listOf(
                nga,
                "https://api.nga.gov/iiif/60f57752-0e44-477c-94e7-18cbf3a7d80f/full/!640,640/0/default.jpg",
                "https://api.nga.gov/iiif/60f57752-0e44-477c-94e7-18cbf3a7d80f/full/!400,400/0/default.jpg"
            ),
            CommonsImage.widgetCandidates(nga, WidgetImageStore.SOURCE_PX)
        )
    }

    private val tretyakov =
        "https://cdn.tretyakov.ru/mytretyakov/25/c59b7bf7c82738c43f903d555ed3080b/c3bb578937b2f73315a7ebab091189b4.jpg"

    @Test fun tretyakovWidgetPrefersTheThumbDerivative() {
        // The big file is 2048px / 270–450 KB and the CDN occasionally resets
        // the connection mid-body; the sibling `thumb/<name>_x2.jpg` is ~35 KB
        // and answers in under two seconds. The widget tries it first, then
        // falls back to the stored big file.
        assertTrue(CommonsImage.isTretyakovUrl(tretyakov))
        val thumb =
            "https://cdn.tretyakov.ru/mytretyakov/25/c59b7bf7c82738c43f903d555ed3080b/thumb/c3bb578937b2f73315a7ebab091189b4_x2.jpg"
        assertEquals(
            listOf(thumb, tretyakov),
            CommonsImage.widgetCandidates(tretyakov, WidgetImageStore.SOURCE_PX)
        )
        // Already a thumb: never double the `/thumb/` segment.
        assertNull(CommonsImage.tretyakovThumb(thumb))
        assertEquals(listOf(thumb), CommonsImage.widgetCandidates(thumb, WidgetImageStore.SOURCE_PX))
    }
}
