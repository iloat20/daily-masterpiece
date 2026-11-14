package com.dailymasterpiece.app.ui.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import kotlin.math.max
import kotlin.math.min

/**
 * Geometry for the zoomable artwork viewer.
 *
 * Kept free of Compose runtime types so the clamping rules — the part that is
 * easy to get subtly wrong and impossible to eyeball without a device — are
 * unit-tested. The composable only feeds it gesture deltas.
 */
object ZoomMath {

    const val MIN_SCALE = 1f

    data class Transform(val scale: Float, val offset: Offset)

    /** Size the image occupies inside the container with `ContentScale.Fit`. */
    fun fittedSize(intrinsic: Size, container: Size): Size {
        // Reading .width of Size.Unspecified throws, so check that first.
        if (!intrinsic.isSpecified || !container.isSpecified) return container
        if (intrinsic.width <= 0f || intrinsic.height <= 0f) return container
        if (container.width <= 0f || container.height <= 0f) return container
        val scale = min(container.width / intrinsic.width, container.height / intrinsic.height)
        return Size(intrinsic.width * scale, intrinsic.height * scale)
    }

    /** How far the scaled image may travel before its edge would leave the frame. */
    fun maxOffset(scale: Float, fitted: Size, container: Size): Offset = Offset(
        max(0f, (fitted.width * scale - container.width) / 2f),
        max(0f, (fitted.height * scale - container.height) / 2f)
    )

    fun clampOffset(offset: Offset, bounds: Offset): Offset = Offset(
        offset.x.coerceIn(-bounds.x, bounds.x),
        offset.y.coerceIn(-bounds.y, bounds.y)
    )

    /**
     * Applies one gesture step.
     *
     * The layer scales around the container centre, so keeping the image point
     * under the fingers still requires compensating the translation:
     *
     *   screen = centre + offset + scale * (image - centre)
     *
     * Solving `screen' = screen + pan` for the new offset gives the expression
     * below. Without it, pinching off-centre drifts the artwork away from the
     * fingers.
     */
    fun transform(
        current: Transform,
        centroid: Offset,
        container: Size,
        fitted: Size,
        pan: Offset,
        zoom: Float,
        maxScale: Float
    ): Transform {
        val scale = (current.scale * zoom).coerceIn(MIN_SCALE, maxScale)
        val ratio = if (current.scale <= 0f) 1f else scale / current.scale
        val centre = Offset(container.width / 2f, container.height / 2f)
        val anchored = current.offset * ratio + (centroid - centre) * (1f - ratio) + pan
        return Transform(scale, clampOffset(anchored, maxOffset(scale, fitted, container)))
    }
}
