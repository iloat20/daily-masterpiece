package com.dailymasterpiece.app.data.img
import com.dailymasterpiece.app.data.repo.Quality

object CommonsImage {
    /** Width requested for full-bleed frames (hero card, viewer base). */
    const val SCREEN_WIDTH = 1080

    // Compiling a Pattern per URL is pure waste on a scrolling grid: these are
    // called once for every tile, on every recomposition that changes the model.
    private val MAX_PARAM_RE = Regex("[?&]max=\\d+")
    private val MAX_PARAM_CAPTURE_RE = Regex("([?&])max=\\d+")
    private val IIIF_REGION_RE = Regex("/full/[^/]+/")

    private const val COMMONS_MARKER = "/wikipedia/commons/"
    // Wikimedia pre-renders these widths. An arbitrary width forces a live
    // thumbnail render, which is slower and occasionally rate-limited.
    private val THUMB_WIDTHS = intArrayOf(320, 480, 640, 800, 1024, 1280, 1600, 2048)
    /** Getty answers 400 above the source; the archive scans top out around 1024. */
    private const val GETTY_MAX_WIDTH = 1024

    fun isCommonsUrl(url: String): Boolean = url.contains("upload.wikimedia.org")

    // Smithsonian IDS is neither IIIF nor a fixed derivative: it renders any
    // size from the same URL, capped by `max`. The original can be several MB,
    // so a width always has to be asked for.
    fun isSmithsonianUrl(url: String): Boolean = url.contains("ids.si.edu")

    // Mia serves two fixed tiers: a 400px `_400` and the unbounded `_full`.
    fun isArtsmiaUrl(url: String): Boolean = url.contains("img.artsmia.org")

    // 故宫 serves its pictures from a Tencent COS bucket and the query string
    // is the resizer (`?imageMogr2/thumbnail/800x/format/jpg`). Earlier picks
    // pointed at digicol.dpm.org.cn, so both hosts counts as a DPM image.
    fun isDpmUrl(url: String): Boolean =
        url.contains("digicol.dpm.org.cn") || url.contains("shuziwenwu-") || url.contains("imageMogr2")

    private fun withMax(url: String, width: Int): String = when {
        url.contains(MAX_PARAM_RE) -> url.replace(MAX_PARAM_CAPTURE_RE, "$1max=$width")
        url.contains("?") -> "$url&max=$width"
        else -> "$url?max=$width"
    }

    private fun dpmResized(url: String, width: Int): String =
        "${url.substringBefore('?')}?imageMogr2/thumbnail/${width}x/format/jpg"

    /** The stored object itself: the query is what shrinks it. */
    private fun dpmOriginal(url: String): String = url.substringBefore('?')

    /** IIIF's own spelling of "the whole file", whatever the source resolution is. */
    private fun iiifMax(url: String): String = url.replace(IIIF_REGION_RE, "/full/max/")

    // V&A, Rijksmuseum, Getty, NGA, SMK and Yale all serve IIIF images: the
    // stored URL is an 800px display variant and the same identifier can be
    // requested larger.
    fun isIiifUrl(url: String): Boolean =
        url.contains("framemark.vam.ac.uk") || url.contains("iiif.micr.io") ||
            url.contains("media.getty.edu") || url.contains("api.nga.gov") ||
            url.contains("iip.smk.dk") || url.contains("images.collections.yale.edu")

    /**
     * The Met's own image endpoint, on the same host as its JSON API:
     * `/api/collection/v1/iiif/{objectID}/main-image`. It is **not** IIIF —
     * there is no size segment and any query string is rejected with a 500 —
     * so every helper below hands it back untouched. It answers with a fixed
     * ~1200px JPEG, and intermittently 500s on a cold request, which is why
     * [com.dailymasterpiece.app.ui.common.CachedArtworkImage] retries once.
     */
    fun isMetApiUrl(url: String): Boolean = url.contains("collectionapi.metmuseum.org/api/collection/v1/iiif")

    /**
     * The image URL for a Met object: the JSON API's own IIIF path, not the
     * `images.metmuseum.org` host `primaryImage` points at. That host is
     * Imperva-fronted and drops the handshake here, and the Commons mirrors
     * sit on an equally blocked domain — the API host is the only one that
     * serves pixels from this network.
     */
    fun metApiImage(objectId: Int): String =
        "https://collectionapi.metmuseum.org/api/collection/v1/iiif/$objectId/main-image"

    /**
     * SMK runs two IIIF hosts. The main one (`iip.smk.dk`) stops answering from
     * this network — TCP connects, then nothing — while the thumbnail gateway
     * (`iip-thumb.smk.dk`) serves the same identifiers and honours every size
     * box we ask for, up to the full `!2400,2400`. Only the host name differs,
     * so the stored URLs stay as they are and the rewrite happens here.
     */
    fun isSmkUrl(url: String): Boolean = url.contains("iip.smk.dk") || url.contains("iip-thumb.smk.dk")

    // Tretyakov serves a `big` file and, beside it, a `thumb/<name>_x2.jpg`
    // derivative that is ~35 KB instead of 300–450 KB. The API exposes both;
    // only the big one is stored in the seed, so the widget derives the thumb
    // path. On a slow connection the thumb is the difference between a panel
    // that paints and one that waits for the worker.
    fun isTretyakovUrl(url: String): Boolean = url.contains("cdn.tretyakov.ru")

    fun tretyakovThumb(url: String): String? {
        if (!isTretyakovUrl(url) || url.contains("/thumb/")) return null
        val slash = url.lastIndexOf('/')
        if (slash <= 0) return null
        val name = url.substring(slash + 1)
        val dot = name.lastIndexOf('.')
        if (dot <= 0) return null
        return url.substring(0, slash + 1) + "thumb/" + name.substring(0, dot) + "_x2" + name.substring(dot)
    }

    private fun smkThumb(url: String): String =
        if (url.contains("iip-thumb.smk.dk")) url else url.replace("iip.smk.dk", "iip-thumb.smk.dk")

    // Getty refuses any `!w,h` larger than the source (HTTP 400) instead of
    // capping it, so a 1024px archive scan cannot be asked for at 2400. `max`
    // is the IIIF spelling of "whatever the file holds" and always answers.
    fun isGettyUrl(url: String): Boolean = url.contains("media.getty.edu")

    fun fileName(originalUrl: String): String = originalUrl.substringAfterLast('/')

    /** Split a Commons original (or an existing thumbnail) into hash1/hash2/name. */
    private data class CommonsPath(val hash1: String, val hash2: String, val name: String)

    private fun parseCommons(originalUrl: String): CommonsPath? {
        val start = originalUrl.indexOf(COMMONS_MARKER)
        if (start < 0) return null
        val rest = originalUrl.substring(start + COMMONS_MARKER.length).substringBefore('?')
        val parts = rest.split('/')
        val path = if (parts.firstOrNull() == "thumb") {
            if (parts.size < 4) return null
            CommonsPath(parts[1], parts[2], parts[3])
        } else {
            if (parts.size < 3) return null
            CommonsPath(parts[0], parts[1], parts[2])
        }
        // SVG/TIFF thumbnails use a different suffix; leave those to FilePath.
        val n = path.name.lowercase()
        return path.takeIf { n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") }
    }

    private fun thumbWidth(width: Int): Int =
        THUMB_WIDTHS.firstOrNull { it >= width } ?: THUMB_WIDTHS.last()

    private fun filePathUrl(originalUrl: String, width: Int): String =
        // parseCommons unwraps an already-sized thumb URL back to the real
        // filename; fileName() alone would return "640px-<name>".
        "https://commons.wikimedia.org/wiki/Special:FilePath/" +
            "${parseCommons(originalUrl)?.name ?: fileName(originalUrl)}?width=$width"

    /**
     * Commons images are served from the static `upload.wikimedia.org` CDN.
     *
     * Previously every request entered through `commons.wikimedia.org/wiki/
     * Special:FilePath?width=...`, which is a 302 to that CDN. On networks
     * where the Commons site is blocked the redirect never happens, so every
     * Commons image silently failed while all other museum CDNs worked.
     * Building the thumbnail URL directly removes that hop.
     */
    private fun commonsThumbUrl(originalUrl: String, width: Int): String? {
        val p = parseCommons(originalUrl) ?: return null
        val w = thumbWidth(width)
        return "https://upload.wikimedia.org/wikipedia/commons/thumb/" +
            "${p.hash1}/${p.hash2}/${p.name}/${w}px-${p.name}"
    }

    // M2 dataset mixes three sources: Commons masterpieces (CDN thumbnails),
    // Cleveland CC0 web images and V&A IIIF display images. The latter two are
    // already display-ready.
    fun displayUrl(originalUrl: String, width: Int = 1080): String =
        if (isCommonsUrl(originalUrl))
            commonsThumbUrl(originalUrl, width) ?: filePathUrl(originalUrl, width)
        else if (isSmkUrl(originalUrl))
            smkThumb(originalUrl)
        else
            originalUrl

    /**
     * Ordered URLs a screen should try. Only Commons has alternatives: a CDN
     * thumbnail first, then the old FilePath entry point, then the master file.
     * Callers advance one step on a Coil error, so a network that blocks one
     * host can still show the painting through another.
     */
    fun candidates(originalUrl: String, width: Int = SCREEN_WIDTH): List<String> {
        if (isGettyUrl(originalUrl)) {
            // The stored URL is the 800px variant Getty actually serves. Keep it
            // behind the capped request: a 1024px request still 400s for a
            // source smaller than the archive cap.
            return listOf(sizedUrl(originalUrl, width), originalUrl).distinct()
        }
        if (!isCommonsUrl(originalUrl)) return listOf(sizedUrl(originalUrl, width))
        return listOf(
            sizedUrl(originalUrl, width),
            filePathUrl(originalUrl, width),
            originalUrl
        ).distinct()
    }

    /**
     * Ordered URLs the widget's background fetch may try for one painting.
     *
     * [candidates] only widens for Commons, but every row in the daily seed is
     * a museum host (210 NGA, 95 Cleveland, 18 Getty, 17 Tretyakov, 8 V&A, …),
     * so a widget that lost its single URL stayed empty until midnight. Widening
     * here costs nothing: the second entry is the stored display variant — the
     * very URL the row was captured with — and the third is half the box for a
     * host that answers slowly.
     */
    fun widgetCandidates(originalUrl: String, width: Int): List<String> = when {
        isCommonsUrl(originalUrl) -> candidates(originalUrl, width)
        isTretyakovUrl(originalUrl) -> listOfNotNull(
            tretyakovThumb(originalUrl),
            originalUrl
        ).distinct()
        isIiifUrl(originalUrl) -> listOf(
            sizedUrl(originalUrl, width),
            sizedUrl(originalUrl, minOf(width, 640)),
            sizedUrl(originalUrl, width / 2)
        ).distinct()
        isSmkUrl(originalUrl) -> listOf(
            sizedUrl(originalUrl, width),
            sizedUrl(originalUrl, minOf(width, 640)),
            sizedUrl(originalUrl, width / 2)
        ).distinct()
        isSmithsonianUrl(originalUrl) || isDpmUrl(originalUrl) -> listOf(
            sizedUrl(originalUrl, width),
            sizedUrl(originalUrl, width / 2)
        ).distinct()
        // Met's endpoint rejects any query string (500) and Cleveland's `_web`
        // file has no size syntax: both hand back the stored URL untouched.
        else -> listOf(originalUrl)
    }

    /**
     * Rendition that the exhibition pre-warm stores on disk.
     *
     * A cached frame only has to fill a gallery wall or a grid tile, so it is
     * deliberately smaller than the network fallback: the zoom viewer and the
     * download action still request [viewerUrl] / [highResUrl] on demand.
     * Mia is the exception to "just ask for a width": it has no arbitrary-size
     * derivative and its `_full.jpg` master is ~16 MB, far too large for a
     * bounded cache, so the fixed 400px tier is used instead.
     */
    fun cacheUrl(originalUrl: String, width: Int): String = when {
        isArtsmiaUrl(originalUrl) -> originalUrl.replace("_full.jpg", "_400.jpg")
        else -> sizedUrl(originalUrl, width)
    }

    /**
     * The file the download button saves: the master, not a screen derivative.
     *
     * The urls in the seed were captured as 800px display variants, so every
     * branch has to put the size segment back to what the source holds. IIIF
     * gets no box at all here — `max` means "the whole file", while a box caps
     * it: NGA answers 2924×4096 for its 12012×16829 scan whatever box is asked,
     * and V&A returns its 2085×2500 negative pixel for pixel. A fixed `!2400`
     * box (the old rule) silently downsampled both.
     */
    fun highResUrl(originalUrl: String): String = when {
        isCommonsUrl(originalUrl) -> originalUrl // Commons original is already full size
        isSmithsonianUrl(originalUrl) -> withMax(originalUrl, 2400)
        isArtsmiaUrl(originalUrl) -> originalUrl.replace("_400.jpg", "_full.jpg")
        isDpmUrl(originalUrl) -> dpmOriginal(originalUrl)
        isSmkUrl(originalUrl) -> iiifMax(smkThumb(originalUrl))
        isIiifUrl(originalUrl) -> iiifMax(originalUrl)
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
        isSmkUrl(originalUrl) -> smkThumb(originalUrl).replace(IIIF_REGION_RE, "/full/!$width,$width/")
        isGettyUrl(originalUrl) -> {
            val box = width.coerceAtMost(GETTY_MAX_WIDTH)
            originalUrl.replace(IIIF_REGION_RE, "/full/!$box,$box/")
        }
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
