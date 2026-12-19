package com.example.launchermetro.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Whether panels animate when they open. A lambda, read once per panel as it opens, so flipping the setting
 * neither recomposes the screen nor animates the panel that is already open.
 */
internal val LocalMenuAnimations = staticCompositionLocalOf<() -> Boolean> { { false } }

/** Opening progress (0 to 1) of the panel that calls this, started at once; null when menus do not animate. */
@Composable
internal fun rememberMenuEntrance(): Animatable<Float, AnimationVector1D>? {
    val enabled = LocalMenuAnimations.current
    val progress = remember { if (enabled()) Animatable(0f) else null }
    if (progress != null) {
        LaunchedEffect(progress) {
            progress.animateTo(1f, tween(MENU_OPEN_DURATION_MS, easing = LinearOutSlowInEasing))
        }
    }
    return progress
}

/**
 * Fades the panel in while it slides down into place. Only the layer changes: the panel has its final layout
 * from the first frame, so its initial focus request works as usual. With null it adds nothing.
 */
internal fun Modifier.menuEntrance(progress: Animatable<Float, AnimationVector1D>?): Modifier =
    if (progress == null) {
        this
    } else {
        graphicsLayer {
            alpha = progress.value
            translationY = (progress.value - 1f) * MENU_OPEN_SLIDE.toPx()
            // Fades each draw call instead of going through an offscreen buffer, which is costly on TV GPUs.
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
    }
