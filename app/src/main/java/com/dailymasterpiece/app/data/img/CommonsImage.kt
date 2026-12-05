package com.dailymasterpiece.app.data.img
import com.dailymasterpiece.app.data.repo.Quality
object CommonsImage {
    const val SCREEN_WIDTH = 1080
    private val MAX_PARAM_RE = Regex("[?&]max=\\d+")
    private val MAX_PARAM_CAPTURE_RE = Regex("([?&])max=\\d+")
    private val IIIF_REGION_RE = Regex("/full/[^/]+/")
    private const val COMMONS_MARKER = "/wikipedia/commons/"
    private val THUMB_WIDTHS = intArrayOf(320, 480, 640, 800, 1024, 1280, 1600, 2048)
    private const val GETTY_MAX_WIDTH = 1024
    fun isCommonsUrl(url: String): Boolean = url.contains("upload.wikimedia.org")
    fun isSmithsonianUrl(url: String): Boolean = url.contains("ids.si.edu")
    fun isArtsmiaUrl(url: String): Boolean = url.contains("img.artsmia.org")
    fun isDpmUrl(url: String): Boolean = url.contains("digicol.dpm.org.cn") || url.contains("shuziwenwu-") || url.contains("imageMogr2")
    private fun withMax(url: String, width: Int): String = when {
        url.contains(MAX_PARAM_RE) -> url.replace(MAX_PARAM_CAPTURE_RE, "$1max=$width")
        url.contains("?") -> "$url&max=$width"
        else -> "$url?max=$width" }
    private fun dpmResized(url: String, width: Int): String =
        "${url.substringBefore('?')}?imageMogr2/thumbnail/${width}x/format/jpg"
    private fun dpmOriginal(url: String): String = url.substringBefore('?')
    private fun iiifMax(url: String): String = url.replace(IIIF_REGION_RE, "/full/max/")
    fun isIiifUrl(url: String): Boolean = url.contains("framemark.vam.ac.uk") || url.contains("iiif.micr.io") ||
            url.contains("media.getty.edu") || url.contains("api.nga.gov") ||
            url.contains("iip.smk.dk") || url.contains("images.collections.yale.edu")
    fun isMetApiUrl(url: String): Boolean = url.contains("collectionapi.metmuseum.org/api/collection/v1/iiif")
    fun metApiImage(objectId: Int): String = "https://collectionapi.metmuseum.org/api/collection/v1/iiif/$objectId/main-image"
    fun isSmkUrl(url: String): Boolean = url.contains("iip.smk.dk") || url.contains("iip-thumb.smk.dk")
    fun isTretyakovUrl(url: String): Boolean = url.contains("cdn.tretyakov.ru")
    fun tretyakovThumb(url: String): String? {
        if (!isTretyakovUrl(url) || url.contains("/thumb/")) return null
        val slash = url.lastIndexOf('/')
        if (slash <= 0) return null
        val name = url.substring(slash + 1)
        val dot = name.lastIndexOf('.')
        if (dot <= 0) return null
        return url.substring(0, slash + 1) + "thumb/" + name.substring(0, dot) + "_x2" + name.substring(dot) }
    private fun smkThumb(url: String): String = if (url.contains("iip-thumb.smk.dk")) url else url.replace("iip.smk.dk", "iip-thumb.smk.dk")
    fun isGettyUrl(url: String): Boolean = url.contains("media.getty.edu")
    fun fileName(originalUrl: String): String = originalUrl.substringAfterLast('/')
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
            CommonsPath(parts[0], parts[1], parts[2]) }
        val n = path.name.lowercase()
        return path.takeIf { n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") } }
    private fun thumbWidth(width: Int): Int =
        THUMB_WIDTHS.firstOrNull { it >= width } ?: THUMB_WIDTHS.last()
    private fun filePathUrl(originalUrl: String, width: Int): String = "https://commons.wikimedia.org/wiki/Special:FilePath/" +
            "${parseCommons(originalUrl)?.name ?: fileName(originalUrl)}?width=$width"
    private fun commonsThumbUrl(originalUrl: String, width: Int): String? {
        val p = parseCommons(originalUrl) ?: return null
        val w = thumbWidth(width)
        return "https://upload.wikimedia.org/wikipedia/commons/thumb/" +
            "${p.hash1}/${p.hash2}/${p.name}/${w}px-${p.name}" }
    fun displayUrl(originalUrl: String, width: Int = 1080): String = if (isCommonsUrl(originalUrl))
            commonsThumbUrl(originalUrl, width) ?: filePathUrl(originalUrl, width)
        else if (isSmkUrl(originalUrl))
            smkThumb(originalUrl)
        else
            originalUrl
    fun candidates(originalUrl: String, width: Int = SCREEN_WIDTH): List<String> {
        if (isGettyUrl(originalUrl)) {
            return listOf(sizedUrl(originalUrl, width), originalUrl).distinct() }
        if (!isCommonsUrl(originalUrl)) return listOf(sizedUrl(originalUrl, width))
        return listOf( sizedUrl(originalUrl, width), filePathUrl(originalUrl, width), originalUrl
        ).distinct() }
    fun widgetCandidates(originalUrl: String, width: Int): List<String> = when {
        isCommonsUrl(originalUrl) -> candidates(originalUrl, width)
        isTretyakovUrl(originalUrl) -> listOfNotNull( tretyakovThumb(originalUrl), originalUrl ).distinct()
        isIiifUrl(originalUrl) -> listOf( sizedUrl(originalUrl, width), sizedUrl(originalUrl, minOf(width, 640)), sizedUrl(originalUrl, width / 2) ).distinct()
        isSmkUrl(originalUrl) -> listOf( sizedUrl(originalUrl, width), sizedUrl(originalUrl, minOf(width, 640)), sizedUrl(originalUrl, width / 2) ).distinct()
        isSmithsonianUrl(originalUrl) || isDpmUrl(originalUrl) -> listOf( sizedUrl(originalUrl, width), sizedUrl(originalUrl, width / 2) ).distinct()
        else -> listOf(originalUrl) }
    fun cacheUrl(originalUrl: String, width: Int): String = when {
        isArtsmiaUrl(originalUrl) -> originalUrl.replace("_full.jpg", "_400.jpg")
        else -> sizedUrl(originalUrl, width) }
    fun highResUrl(originalUrl: String): String = when {
        isCommonsUrl(originalUrl) -> originalUrl
        isSmithsonianUrl(originalUrl) -> withMax(originalUrl, 2400)
        isArtsmiaUrl(originalUrl) -> originalUrl.replace("_400.jpg", "_full.jpg")
        isDpmUrl(originalUrl) -> dpmOriginal(originalUrl)
        isSmkUrl(originalUrl) -> iiifMax(smkThumb(originalUrl))
        isIiifUrl(originalUrl) -> iiifMax(originalUrl)
        else -> originalUrl.replace("_web.jpg", "_print.jpg") }
    fun sizedUrl(originalUrl: String, width: Int = 1080): String = when {
        isCommonsUrl(originalUrl) -> displayUrl(originalUrl, width)
        isSmithsonianUrl(originalUrl) -> withMax(originalUrl, width)
        isArtsmiaUrl(originalUrl) ->
            if (width <= 420) originalUrl.replace("_full.jpg", "_400.jpg") else originalUrl
        isDpmUrl(originalUrl) -> dpmResized(originalUrl, width)
        isSmkUrl(originalUrl) -> smkThumb(originalUrl).replace(IIIF_REGION_RE, "/full/!$width,$width/")
        isGettyUrl(originalUrl) -> {
            val box = width.coerceAtMost(GETTY_MAX_WIDTH)
            originalUrl.replace(IIIF_REGION_RE, "/full/!$box,$box/") }
        isIiifUrl(originalUrl) -> originalUrl.replace(IIIF_REGION_RE, "/full/!$width,$width/")
        else -> originalUrl }
    fun viewerUrl(originalUrl: String, width: Int = 2048): String = sizedUrl(originalUrl, width)
    fun downloadUrl(originalUrl: String, quality: Quality): String = when (quality) {
        Quality.ORIGINAL -> highResUrl(originalUrl)
        Quality.LARGE -> if (isCommonsUrl(originalUrl)) displayUrl(originalUrl, 2000) else highResUrl(originalUrl)
        Quality.SMALL -> displayUrl(originalUrl, 800) } }
