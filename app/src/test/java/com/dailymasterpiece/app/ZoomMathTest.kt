package com.dailymasterpiece.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.dailymasterpiece.app.ui.common.ZoomMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The zoom viewer's clamping is the part that cannot be eyeballed without a
 * device: a wrong sign or a missing bound shows up as artwork drifting away
 * from the fingers, or as an empty band at the edge after a pinch.
 */
class ZoomMathTest {

    private val container = Size(1000f, 1000f)
    private val centre = Offset(500f, 500f)

    @Test
    fun fittedSizePreservesAspectAndStaysInsideTheFrame() {
        val fitted = ZoomMath.fittedSize(Size(2000f, 1000f), container)
        assertEquals(1000f, fitted.width, 0.01f)
        assertEquals(500f, fitted.height, 0.01f)
    }

    @Test
    fun unspecifiedIntrinsicSizeFallsBackToTheContainer() {
        // Size.Unspecified is NaN until Coil reports the bitmap dimensions.
        val fitted = ZoomMath.fittedSize(Size.Unspecified, container)
        assertEquals(container, fitted)
    }

    @Test
    fun nothingMovesAtScaleOne() {
        assertEquals(Offset.Zero, ZoomMath.maxOffset(1f, Size(1000f, 500f), container))
        val next = ZoomMath.transform(
            ZoomMath.Transform(1f, Offset.Zero), centre, container, container,
            pan = Offset(400f, 400f), zoom = 1f, maxScale = 4f
        )
        assertEquals(Offset.Zero, next.offset)
    }

    @Test
    fun pinchAtTheCentreKeepsTheArtworkCentred() {
        val next = ZoomMath.transform(
            ZoomMath.Transform(1f, Offset.Zero), centre, container, container,
            pan = Offset.Zero, zoom = 2f, maxScale = 4f
        )
        assertEquals(2f, next.scale, 0.001f)
        assertEquals(0f, next.offset.x, 0.001f)
        assertEquals(0f, next.offset.y, 0.001f)
    }

    @Test
    fun pinchOffCentreKeepsThePointUnderTheFingers() {
        val centroid = Offset(800f, 500f)
        val next = ZoomMath.transform(
            ZoomMath.Transform(1f, Offset.Zero), centroid, container, container,
            pan = Offset.Zero, zoom = 2f, maxScale = 4f
        )
        // image point 800px from the left must still project to x = 800
        val projected = centre.x + next.offset.x + next.scale * (800f - centre.x)
        assertEquals(800f, projected, 0.5f)
    }

    @Test
    fun panIsClampedToTheImageEdge() {
        val atMax = ZoomMath.transform(
            ZoomMath.Transform(2f, Offset.Zero), centre, container, container,
            pan = Offset(5000f, 0f), zoom = 1f, maxScale = 4f
        )
        // (1000 * 2 - 1000) / 2 allows exactly 500px of travel
        assertEquals(500f, atMax.offset.x, 0.01f)
    }

    @Test
    fun zoomCannotExceedTheLimit() {
        val next = ZoomMath.transform(
            ZoomMath.Transform(1f, Offset.Zero), centre, container, container,
            pan = Offset.Zero, zoom = 20f, maxScale = 4f
        )
        assertEquals(4f, next.scale, 0.001f)
    }

    @Test
    fun zoomingBackOutRecentres() {
        val next = ZoomMath.transform(
            ZoomMath.Transform(2f, Offset(300f, 120f)), centre, container, container,
            pan = Offset.Zero, zoom = 0.1f, maxScale = 4f
        )
        assertEquals(1f, next.scale, 0.001f)
        assertEquals(Offset.Zero, next.offset)
    }

    @Test
    fun letterboxedImageHasNoVerticalSlack() {
        val fitted = Size(1000f, 500f)  // fills the width, barred top and bottom
        val bounds = ZoomMath.maxOffset(2f, fitted, container)
        assertEquals(500f, bounds.x, 0.01f)
        assertEquals(0f, bounds.y, 0.01f)
    }

    @Test
    fun nativeScaleCanGoBelowFitForASmallBitmap() {
        val fitted = Size(500f, 500f)
        val next = ZoomMath.transform(
            ZoomMath.Transform(1f, Offset.Zero), centre, container, fitted,
            pan = Offset.Zero, zoom = 0.5f, maxScale = 4f, minScale = 0.5f
        )
        assertEquals(0.5f, next.scale, 0.001f)
        assertEquals(Offset.Zero, next.offset)
    }

    @Test
    fun nativeScaleIsTheFloorForPinchingOut() {
        val fitted = Size(2000f, 1000f)
        val next = ZoomMath.transform(
            ZoomMath.Transform(2f, Offset.Zero), centre, container, fitted,
            pan = Offset.Zero, zoom = 0.1f, maxScale = 4f, minScale = 2f
        )
        assertEquals(2f, next.scale, 0.001f)
    }
}
