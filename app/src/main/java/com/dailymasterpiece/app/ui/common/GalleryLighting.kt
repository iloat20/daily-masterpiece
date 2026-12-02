package com.dailymasterpiece.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.lighting.DirectionalLight
import androidx.compose.ui.lighting.Light
import androidx.compose.ui.lighting.LightPosition
import androidx.compose.ui.lighting.SpotLight
import androidx.compose.ui.lighting.SurfaceGeometrySpec
import androidx.compose.ui.lighting.SurfaceMaterial
import androidx.compose.ui.lighting.illuminate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

/**
 * A small, deliberately restrained use of Compose 1.14's lighting API.
 *
 * The light is applied to the *mounting* — the moulding, the mat board and the
 * empty wall behind a bare canvas — never to the painting itself. A museum app
 * must not tint the work it is showing; the frame can catch the room light, the
 * canvas cannot.
 *
 * On API < 33 the platform shader is unavailable and [illuminate] is a no-op,
 * so the same modifier can be used on every minSdk 26 device without a guard.
 */
@Composable
internal fun Modifier.galleryLight(
    shape: Shape = RectangleShape,
    intensity: Float = 0.9f,
    specularColor: Color = LocalThemeColors.current.accent,
    specularShininess: Float = 22f,
    diffuseAlpha: Float = 0.14f,
    bevelWidth: Dp? = null,
    extraLights: List<Light> = emptyList()
): Modifier {
    val c = LocalThemeColors.current
    val keyLight = remember(intensity, specularColor) {
        DirectionalLight(
            color = Color.White,
            // directionZ is positive towards the viewer: with a negative z
            // the light sits behind the wall and nDotL never reaches 0.
            directionX = -0.34f,
            directionY = -0.92f,
            directionZ = 0.48f,
            intensity = intensity
        )
    }
    val fillLight = remember(c.accent) {
        DirectionalLight(
            color = c.accent,
            directionX = 0.55f,
            directionY = 0.18f,
            directionZ = 0.30f,
            intensity = 0.16f
        )
    }
    val material = remember(specularColor, specularShininess, diffuseAlpha) {
        SurfaceMaterial.None
            // A low-alpha white diffuse keeps the existing wall/frame colour;
            // the gold specular is the light the surface visibly adds back.
            .diffuse(Color.White.copy(alpha = diffuseAlpha))
            .specular(specularColor, specularShininess)
            .fresnel(0.28f, 0.38f)
    }
    val geometry = remember(shape, bevelWidth) {
        if (bevelWidth == null) {
            SurfaceGeometrySpec.flat(shape, thickness = 1.dp)
        } else {
            // A convex bevel is what makes the frame lip catch a highlight
            // instead of washing the whole moulding with a flat shade.
            SurfaceGeometrySpec.convex(
                shape = shape,
                thickness = 2.dp,
                bevelWidth = bevelWidth
            )
        }
    }
    return illuminate(
        lights = listOf(keyLight, fillLight) + extraLights,
        surfaceMaterial = material,
        surfaceGeometrySpec = geometry
    )
}

/**
 * A pool of light on the gallery wall behind a detail-page painting.
 *
 * It lives *behind* [ArtworkViewer], so the letterbox around a landscape or
 * portrait canvas glows while the paint itself stays untouched. This is the
 * visible half of the 1.14 lighting work: a directional surface that catches
 * the room light without drawing a frame the detail page deliberately omits.
 */
@Composable
fun GalleryLightPool(modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    BoxWithConstraints(modifier.clipToBounds()) {
        // A spot on the wall above the canvas gives the detail page a bounded
        // pool of light; the radial gradient is the fallback on API < 33.
        val spot = remember(maxWidth, maxHeight, c.accent) {
            SpotLight(
                color = Color.White.copy(alpha = 0.62f),
                position = LightPosition.Local(
                    DpOffset(
                        x = maxWidth * 0.50f,
                        y = -maxHeight * 0.22f
                    )
                ),
                targetOffset = DpOffset(x = 0.dp, y = maxHeight * 0.72f),
                elevation = 180.dp,
                falloffRadius = maxOf(maxOf(maxWidth, maxHeight) * 2.2f, 320.dp),
                coneAngleDegrees = 58f,
                intensity = 0.42f
            )
        }
        val lighting = Modifier.galleryLight(
            shape = RectangleShape,
            intensity = 0.55f,
            specularShininess = 30f,
            diffuseAlpha = 0.18f,
            extraLights = listOf(spot)
        )
        Box(Modifier.matchParentSize().then(lighting)) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            c.surface.copy(alpha = 0.44f),
                            c.wall.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.50f, -size.height * 0.04f),
                        radius = size.width * 0.88f
                    )
                )
            }
        }
    }
}
