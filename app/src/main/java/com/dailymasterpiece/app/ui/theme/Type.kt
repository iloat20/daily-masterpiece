package com.dailymasterpiece.app.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.dailymasterpiece.app.R

/**
 * The app speaks in Google Sans Flex (SIL OFL 1.1), bundled at
 * `res/font/google_sans_flex.ttf`.
 *
 * The shipped file is the upstream variable master with two axes kept — weight
 * (`wght` 1–1000) and slant (`slnt` −10–0) — and width / optical size / roundness
 * fixed at their defaults. That takes 3.9 MB down to ~340 KB without losing the
 * weights the UI actually asks for.
 *
 * The face carries no CJK glyphs: Chinese falls through to the platform's
 * system sans (Noto Sans CJK on AOSP, the vendor sans elsewhere), exactly the
 * pairing Google's own Chinese products use. Do not add a serif fallback — the
 * app deliberately moved off serif, and a mixed serif/sans line would look like
 * a font bug rather than a choice.
 */
private fun googleSans(weight: Int, italic: Boolean = false): Font = Font(
    resId = R.font.google_sans_flex,
    weight = FontWeight(weight),
    style = if (italic) FontStyle.Italic else FontStyle.Normal,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        // slnt is negative for italics; the axis stops at −10.
        FontVariation.slant(if (italic) -10f else 0f)
    )
)

val GoogleSans: FontFamily = FontFamily(
    googleSans(300),
    googleSans(400),
    googleSans(500),
    googleSans(600),
    googleSans(700),
    googleSans(800),
    googleSans(400, italic = true),
    googleSans(600, italic = true)
)

/**
 * Canvas-drawn surfaces (the share card) cannot use a Compose FontFamily, so
 * they borrow the same resource as an android.graphics.Typeface. API 28+ gets a
 * real weight instance from the variable axis; 26–27 fall back to the platform's
 * synthetic bold, which is the best Typeface.create can do there.
 */
object GoogleSansTypefaces {

    fun regular(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.google_sans_flex) ?: Typeface.SANS_SERIF

    fun bold(context: Context): Typeface {
        val base = regular(context)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(base, 700, false)
        } else {
            Typeface.create(base, Typeface.BOLD)
        }
    }
}

/**
 * Material 3 builds its default styles on `FontFamily.Default`; every one of the
 * fifteen roles is copied onto [GoogleSans] so buttons, fields, navigation and
 * plain `Text` all inherit the same face without each call site passing one.
 */
val AppTypography: Typography = Typography().let { base ->
    Typography(
        displayLarge = base.displayLarge.copy(fontFamily = GoogleSans),
        displayMedium = base.displayMedium.copy(fontFamily = GoogleSans),
        displaySmall = base.displaySmall.copy(fontFamily = GoogleSans),
        headlineLarge = base.headlineLarge.copy(fontFamily = GoogleSans),
        headlineMedium = base.headlineMedium.copy(fontFamily = GoogleSans),
        headlineSmall = base.headlineSmall.copy(fontFamily = GoogleSans),
        titleLarge = base.titleLarge.copy(fontFamily = GoogleSans),
        titleMedium = base.titleMedium.copy(fontFamily = GoogleSans),
        titleSmall = base.titleSmall.copy(fontFamily = GoogleSans),
        bodyLarge = base.bodyLarge.copy(fontFamily = GoogleSans),
        bodyMedium = base.bodyMedium.copy(fontFamily = GoogleSans),
        bodySmall = base.bodySmall.copy(fontFamily = GoogleSans),
        labelLarge = base.labelLarge.copy(fontFamily = GoogleSans),
        labelMedium = base.labelMedium.copy(fontFamily = GoogleSans),
        labelSmall = base.labelSmall.copy(fontFamily = GoogleSans)
    )
}
