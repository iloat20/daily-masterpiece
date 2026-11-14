package com.dailymasterpiece.app.ui.theme
import androidx.compose.ui.graphics.Color
data class ThemeColors(
    val wall: Color, val surface: Color, val ink: Color, val muted: Color,
    val accent: Color, val accent2: Color, val seal: Color, val onAccent: Color,
    val frame: Color, val matte: Color,
    // The passe-partout around a mounted painting. A gallery mat is physical
    // paper, so it stays near-white in every theme.
    val matBoard: Color
)
val Nocturne = ThemeColors(Color(0xFF16130F), Color(0xFF221C14), Color(0xFFEDE4D3), Color(0xFFA89B83), Color(0xFFC9A35C), Color(0xFFE3C07F), Color(0xFFB54534), Color(0xFF241C0E), Color(0xFF0D0B08), Color(0xFFC9A35C), Color(0xFFF2EDE2))
val Archive = ThemeColors(Color(0xFFEFE7D6), Color(0xFFFBF7EC), Color(0xFF2B2620), Color(0xFF7D7360), Color(0xFFA63A2B), Color(0xFF31567A), Color(0xFFA63A2B), Color(0xFFFBF7EC), Color(0xFF2B2620), Color(0xFFF6F1E4), Color(0xFFF6F1E4))
val Mineral = ThemeColors(Color(0xFF0E2A2D), Color(0xFF1A4046), Color(0xFFEAE5D1), Color(0xFF9CB4AA), Color(0xFF5AA583), Color(0xFF4A86B0), Color(0xFFB54534), Color(0xFF08201A), Color(0xFF0A2023), Color(0xFFC8A24A), Color(0xFFF2EDE2))
