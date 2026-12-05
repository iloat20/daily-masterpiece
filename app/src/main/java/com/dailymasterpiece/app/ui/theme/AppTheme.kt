package com.dailymasterpiece.app.ui.theme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
/** 全应用只有一套配色「暗厅」，主题切换已移除。 */
val LocalThemeColors = staticCompositionLocalOf { Gallery }
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val colors = Gallery
    val scheme = darkColorScheme(
        primary = colors.accent,
        background = colors.wall,
        surface = colors.surface,
        onBackground = colors.ink,
        onSurface = colors.ink
    )
    CompositionLocalProvider(LocalThemeColors provides colors) {
        MaterialTheme( colorScheme = scheme, motionScheme = MotionScheme.expressive(), typography = AppTypography, content = content
        ) } }
