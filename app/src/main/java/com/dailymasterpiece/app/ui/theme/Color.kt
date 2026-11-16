package com.dailymasterpiece.app.ui.theme
import androidx.compose.ui.graphics.Color
data class ThemeColors(
    val wall: Color, val surface: Color, val ink: Color, val muted: Color,
    val accent: Color, val accent2: Color, val seal: Color, val onAccent: Color,
    val frame: Color, val matte: Color,
    // The passe-partout around a mounted painting. A gallery mat is physical
    // board, so it stays a dark board — read as a painted bevel, one shade
    // deeper than the moulding that surrounds it. (It was white paper until
    // the wall itself became the darkest thing in the room.)
    val matBoard: Color
)
// `matte` is the hairline colour — borders, rules, frame bevels. It must stay
// a neutral warm gray, NOT the accent: both used to be the same gold, and every
// outlined box in the app (search field, cards, settings panels, the zoom
// viewer's moulding) rendered as a yellow outline.
val Nocturne = ThemeColors(Color(0xFF16130F), Color(0xFF221C14), Color(0xFFEDE4D3), Color(0xFFA89B83), Color(0xFFC9A35C), Color(0xFFE3C07F), Color(0xFFB54534), Color(0xFF241C0E), Color(0xFF0D0B08), Color(0xFFA89B83), Color(0xFF050403))
val Archive = ThemeColors(Color(0xFFEFE7D6), Color(0xFFFBF7EC), Color(0xFF2B2620), Color(0xFF7D7360), Color(0xFFA63A2B), Color(0xFF31567A), Color(0xFFA63A2B), Color(0xFFFBF7EC), Color(0xFF2B2620), Color(0xFFF6F1E4), Color(0xFF171310))
val Mineral = ThemeColors(Color(0xFF0E2A2D), Color(0xFF1A4046), Color(0xFFEAE5D1), Color(0xFF9CB4AA), Color(0xFF5AA583), Color(0xFF4A86B0), Color(0xFFB54534), Color(0xFF08201A), Color(0xFF0A2023), Color(0xFF9CB4AA), Color(0xFF041215))
