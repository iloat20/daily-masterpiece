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
 * 画廊光照：只照画框、卡纸、展签与墙面，**不照画布**（画作最后绘制）。
 *
 * 主光偏冷白、补光取主题 accent 但强度很低，让框条有一道温和的高光而不是金属反光。
 * `directionZ` 必须为正（朝观察者），否则表面完全不亮。
 */
@Composable
internal fun Modifier.galleryLight( shape: Shape = RectangleShape, intensity: Float = 0.9f, specularColor: Color = LocalThemeColors.current.accent, specularShininess: Float = 22f, diffuseAlpha: Float = 0.14f,
    bevelWidth: Dp? = null, extraLights: List<Light> = emptyList()
): Modifier {
    val c = LocalThemeColors.current
    val keyLight = remember(intensity, specularColor) {
        DirectionalLight( color = Color.White, directionX = -0.34f, directionY = -0.92f, directionZ = 0.48f, intensity = intensity
        ) }
    val fillLight = remember(c.accent) {
        DirectionalLight( color = c.accent, directionX = 0.55f, directionY = 0.18f, directionZ = 0.30f, intensity = 0.10f
        ) }
    val material = remember(specularColor, specularShininess, diffuseAlpha) {
        SurfaceMaterial.None.diffuse(Color.White.copy(alpha = diffuseAlpha)).specular(specularColor, specularShininess)
            .fresnel(0.22f, 0.32f) }
    val geometry = remember(shape, bevelWidth) {
        if (bevelWidth == null) {
            SurfaceGeometrySpec.flat(shape, thickness = 1.dp)
        } else {
            SurfaceGeometrySpec.convex( shape = shape, thickness = 2.dp, bevelWidth = bevelWidth
            ) } }
    return illuminate( lights = listOf(keyLight, fillLight) + extraLights, surfaceMaterial = material, surfaceGeometrySpec = geometry
    ) }
/** 墙面光池：详情页画作背后的一束洗墙光。强度压低，边缘靠 falloff 化开。 */
@Composable
fun GalleryLightPool(modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    BoxWithConstraints(modifier.clipToBounds()) {
        val spot = remember(maxWidth, maxHeight, c.accent) {
            SpotLight( color = Color.White.copy(alpha = 0.55f), position = LightPosition.Local( DpOffset( x = maxWidth * 0.50f, y = -maxHeight * 0.22f ) ), targetOffset = DpOffset(x = 0.dp, y = maxHeight * 0.72f),
                elevation = 180.dp, falloffRadius = maxOf(maxOf(maxWidth, maxHeight) * 2.2f, 320.dp), coneAngleDegrees = 58f, intensity = 0.32f
            ) }
        val lighting = Modifier.galleryLight( shape = RectangleShape, intensity = 0.45f, specularShininess = 30f, diffuseAlpha = 0.14f, extraLights = listOf(spot) )
        Box(Modifier.matchParentSize().then(lighting)) {
            Canvas(Modifier.matchParentSize()) {
                drawRect( brush = Brush.radialGradient( colors = listOf( c.surface.copy(alpha = 0.36f), c.wall.copy(alpha = 0.12f), Color.Transparent ), center = Offset(size.width * 0.50f, -size.height * 0.04f),
                        radius = size.width * 0.88f )
                ) } } } }
/**
 * 暗角：把墙面四角压向近黑，视线自然收拢到画面中心。
 *
 * 这是暗厅最关键的一层——真实展厅的墙角几乎没有光。叠在所有页面之上、
 * 不拦截触摸；中心完全透明，所以画作本身的亮度一点不受影响。
 */
@Composable
fun WallVignette(modifier: Modifier = Modifier) {
    val c = LocalThemeColors.current
    Canvas(modifier) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Transparent, c.shadow.copy(alpha = 0.34f), c.shadow.copy(alpha = 0.62f)),
                center = Offset(size.width * 0.5f, size.height * 0.46f),
                radius = maxOf(size.width, size.height) * 0.78f
            )
        )
    }
}
