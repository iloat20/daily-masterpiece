package com.dailymasterpiece.app.ui.theme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.dailymasterpiece.app.data.repo.AppTheme
val LocalThemeColors = staticCompositionLocalOf { Nocturne }
val LocalAppTheme = staticCompositionLocalOf { AppTheme.NOCTURNE }
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(theme: AppTheme, content: @Composable () -> Unit) {
    val colors = when (theme) { AppTheme.NOCTURNE -> Nocturne; AppTheme.ARCHIVE -> Archive; AppTheme.MINERAL -> Mineral }
    val scheme = if (theme == AppTheme.ARCHIVE)
        lightColorScheme(primary = colors.accent, background = colors.wall, surface = colors.surface, onBackground = colors.ink, onSurface = colors.ink)
    else darkColorScheme(primary = colors.accent, background = colors.wall, surface = colors.surface, onBackground = colors.ink, onSurface = colors.ink)
    CompositionLocalProvider(LocalThemeColors provides colors, LocalAppTheme provides theme) {
        MaterialTheme(
            colorScheme = scheme,
            // Expressive gives the few controls that do animate (favorite,
            // download state, tab tint) a slightly more physical spring. The
            // gallery stays calm because only these surfaces ask for it.
            motionScheme = MotionScheme.expressive(),
            typography = AppTypography,
            content = content
        )
    }
}