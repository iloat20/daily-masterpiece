package com.dailymasterpiece.app.data.img
import com.dailymasterpiece.app.data.repo.Quality
object CommonsImage {
    fun fileName(originalUrl: String): String = originalUrl.substringAfterLast('/')
    fun displayUrl(originalUrl: String, width: Int = 1080): String =
        "https://commons.wikimedia.org/wiki/Special:FilePath/${fileName(originalUrl)}?width=$width"
    fun downloadUrl(originalUrl: String, quality: Quality): String = when (quality) {
        Quality.ORIGINAL -> originalUrl
        Quality.LARGE -> displayUrl(originalUrl, 2000)
        Quality.SMALL -> displayUrl(originalUrl, 800)
    }
}