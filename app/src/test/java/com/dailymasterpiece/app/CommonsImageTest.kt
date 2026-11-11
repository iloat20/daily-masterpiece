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
}