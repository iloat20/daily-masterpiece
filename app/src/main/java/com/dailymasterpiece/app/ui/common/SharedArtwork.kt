package com.dailymasterpiece.app.ui.common
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.sharedArtworkModifier( sharedTransitionScope: SharedTransitionScope?, animatedVisibilityScope: AnimatedVisibilityScope?, key: String
): Modifier {
    if (sharedTransitionScope == null || animatedVisibilityScope == null) return this
    return with(sharedTransitionScope) {
        this@sharedArtworkModifier.sharedElement( sharedContentState = rememberSharedContentState(key = key), animatedVisibilityScope = animatedVisibilityScope
        ) } }
