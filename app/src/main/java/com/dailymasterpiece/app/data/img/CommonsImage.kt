package com.dailymasterpiece.app.data.img
import com.dailymasterpiece.app.data.repo.Quality

object CommonsImage {
    /** Width requested for full-bleed frames (hero card, viewer base). */
    const val SCREEN_WIDTH = 1080

    // Compiling a Pattern per URL is pure waste on a scrolling grid: these are
    // called once for every tile, on every recomposition that changes the model.
    private val MAX_PARAM_RE = Regex("[?&]max=\\d+")
    private val MAX_PARAM_CAPTURE_RE = Regex("([?&])max=\\d+")
    private val IIIF_2400_RE = Regex("/full/!\\d+,\\d+/")
    private val IIIF_REGION_RE = Regex("/full/[^/]+/")

    fun isCommonsUrl(url: String): Boolean = url.contains("upload.wikimedia.org")

    // Smithsonian IDS is neither IIIF nor a fixed derivative: it renders any
    // size from the same URL, capped by `max`. The original can be several MB,
    // so a width always has to be asked for.
    fun isSmithsonianUrl(url: String): Boolean = url.contains("ids.si.edu")

    // Mia serves two fixed tiers: a 400px `_400` and the unbounded `_full`.
    fun isArtsmiaUrl(url: String): Boolean = url.contains("img.artsmia.org")

    // 故宫 images live on a Tencent COS bucket; the query string is the resizer.
    fun isDpmUrl(url: String): Boolean = url.contains("digicol.dpm.org.cn")

    private fun withMax(url: String, width: Int): String = when {
        url.contains(MAX_PARAM_RE) -> url.replace(MAX_PARAM_CAPTURE_RE, "$1max=$width")
        url.contains("?") -> "$url&max=$width"
        else -> "$url?max=$width"
    }

    private fun dpmResized(url: String, width: Int): String =
        "${url.substringBefore('?')}?imageMogr2/thumbnail/${width}x/format/jpg"

    // V&A, Rijksmuseum, Getty, NGA, SMK and Yale all serve IIIF images: the
    // stored URL is an 800px display variant and the same identifier can be
    // requested larger.
    fun isIiifUrl(url: String): Boolean =
        url.contains("framemark.vam.ac.uk") || url.contains("iiif.micr.io") ||
            url.contains("media.getty.edu") || url.contains("api.nga.gov") ||
            url.contains("iip.smk.dk") || url.contains("images.collections.yale.edu")

    fun fileName(originalUrl: String): String = originalUrl.substringAfterLast('/')

    // M2 dataset mixes three sources: Commons masterpieces (FilePath
    // thumbnails), Cleveland CC0 web images and V&A IIIF display images.
    // The latter two are already display-ready.
    fun displayUrl(originalUrl: String, width: Int = 1080): String =
        if (isCommonsUrl(originalUrl))
            "https://commons.wikimedia.org/wiki/Special:FilePath/${fileName(originalUrl)}?width=$width"
        else
            originalUrl

    fun highResUrl(originalUrl: String): String = when {
        isCommonsUrl(originalUrl) -> originalUrl // Commons original is already full size
        isSmithsonianUrl(originalUrl) -> withMax(originalUrl, 2400)
        isArtsmiaUrl(originalUrl) -> originalUrl.replace("_400.jpg", "_full.jpg")
        isDpmUrl(originalUrl) -> originalUrl.substringBefore('?') // COS original
        isIiifUrl(originalUrl) -> originalUrl.replace(IIIF_2400_RE, "/full/!2400,2400/")
        else -> originalUrl.replace("_web.jpg", "_print.jpg") // Cleveland web -> print
    }

    /**
     * On-screen rendition of a given width.
     *
     * Not [highResUrl]: that one is for downloads and can point at an unbounded
     * master (a Commons original is often 40 MB, Rijks uses `max`, Cleveland's
     * print file runs to several MB). Screen decoding must stay cheap, so the
     * width is capped and Cleveland keeps its ~1600px `_web` derivative.
     */
    fun sizedUrl(originalUrl: String, width: Int = 1080): String = when {
        isCommonsUrl(originalUrl) -> displayUrl(originalUrl, width)
        isSmithsonianUrl(originalUrl) -> withMax(originalUrl, width)
        isArtsmiaUrl(originalUrl) ->
            if (width <= 420) originalUrl.replace("_full.jpg", "_400.jpg") else originalUrl
        isDpmUrl(originalUrl) -> dpmResized(originalUrl, width)
        isIiifUrl(originalUrl) -> originalUrl.replace(IIIF_REGION_RE, "/full/!$width,$width/")
        else -> originalUrl
    }

    /** Largest tier the zoom viewer may decode, still capped for on-screen use. */
    fun viewerUrl(originalUrl: String, width: Int = 2048): String = sizedUrl(originalUrl, width)

    fun downloadUrl(originalUrl: String, quality: Quality): String = when (quality) {
        Quality.ORIGINAL -> highResUrl(originalUrl)
        Quality.LARGE -> if (isCommonsUrl(originalUrl)) displayUrl(originalUrl, 2000) else highResUrl(originalUrl)
        Quality.SMALL -> displayUrl(originalUrl, 800)
    }
}
