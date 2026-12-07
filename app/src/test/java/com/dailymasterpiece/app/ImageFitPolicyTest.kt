package com.dailymasterpiece.app

import androidx.compose.ui.layout.ContentScale
import com.dailymasterpiece.app.domain.ImageFitPolicy
import com.dailymasterpiece.app.domain.Museums
import com.dailymasterpiece.app.ui.common.artworkContentScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CC BY-NC-ND 的 ND 条款禁止改编与歪曲变形，非等比裁切会改变构图，
 * 因此伦敦国家美术馆的图在 App 内只能等比缩放（Fit），留白由装裱底板承担。
 */
class ImageFitPolicyTest {

    private val nglUrl =
        "https://www.nationalgallery.org.uk/media/up4f4xoa/l-0995-00-000007-web-hd.jpg?rmode=max&width=1200"

    @Test
    fun nationalGalleryImagesRefuseCroppingWhateverTheEntryPoint() {
        assertFalse(ImageFitPolicy.allowsCropForUrl(nglUrl))
        assertFalse(ImageFitPolicy.allowsCropForId("ngl-L995"))
        assertFalse(ImageFitPolicy.allowsCropForMuseum(Museums.NGL))
        assertFalse(ImageFitPolicy.allowsCropForMuseum("伦敦国家美术馆"))
    }

    @Test
    fun otherSourcesKeepTheirCropAndBlankInputStaysHarmless() {
        assertTrue(ImageFitPolicy.allowsCropForUrl("https://collections.louvre.fr/media/cache/large/x.JPG"))
        assertTrue(ImageFitPolicy.allowsCropForUrl("https://openaccess-cdn.clevelandart.org/x.jpg"))
        assertTrue(ImageFitPolicy.allowsCropForId("louvre-cl010052603"))
        assertTrue(ImageFitPolicy.allowsCropForMuseum(Museums.LOUVRE))
        assertTrue(ImageFitPolicy.allowsCropForUrl(null))
        assertTrue(ImageFitPolicy.allowsCropForMuseum(null))
    }

    @Test
    fun contentScaleHelperFollowsThePolicy() {
        assertEquals(ContentScale.Fit, artworkContentScale(nglUrl))
        assertEquals(ContentScale.Crop, artworkContentScale("https://iiif.micr.io/x/full/!800,800/0/default.jpg"))
    }

    /**
     * 回归护栏：任何渲染点只要写了 ContentScale.Crop，就必须同时引用策略，
     * 这样以后有人把 NGL 的图悄悄改回 Crop 会在单测里立刻失败。
     */
    @Test
    fun everyRenderingSiteConsultsThePolicy() {
        val root = File("src/main/java/com/dailymasterpiece/app")
        assertTrue("unit tests must run from the app module dir", root.isDirectory)
        val files = listOf(
            "ui/explore/ExploreScreen.kt",
            "ui/explore/ExhibitionArt.kt",
            "ui/explore/CollectionScreen.kt",
            "ui/explore/ExploreDetailScreen.kt",
            "ui/detail/DetailScreen.kt",
            "ui/detail/ShareCard.kt",
            "ui/common/ZoomableArtwork.kt",
            "widget/ArtworkWidget.kt",
        )
        for (rel in files) {
            val src = File(root, rel).readText()
            if (!src.contains("ContentScale.Crop")) continue
            assertTrue("$rel crops artwork but ignores ImageFitPolicy",
                src.contains("ImageFitPolicy") || src.contains("artworkContentScale"))
        }
    }
}
