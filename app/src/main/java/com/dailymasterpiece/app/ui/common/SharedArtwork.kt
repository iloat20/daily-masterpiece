package com.dailymasterpiece.app.ui.common

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The painting's shared-element bridge between a wall/card and its detail page.
 *
 * The key must be identical at both ends. Today and Explore use separate
 * prefixes because their ids are different namespaces (a Room painting id and a
 * museum source id), even when they happen to be the same number.
 *
 * A null scope is the non-animated fallback: previews, tests and any screen
 * rendered outside [SharedTransitionLayout] simply draw the artwork normally.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.sharedArtworkModifier(
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    key: String
): Modifier {
    if (sharedTransitionScope == null || animatedVisibilityScope == null) return this
    return with(sharedTransitionScope) {
        this@sharedArtworkModifier.sharedElement(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = animatedVisibilityScope
        )
    }
}
