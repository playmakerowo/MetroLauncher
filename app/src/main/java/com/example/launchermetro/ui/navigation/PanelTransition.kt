package com.example.launchermetro.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.min

/**
 * True while a panel plays its closing animation. The content is the same live content, kept composed, but it must be
 * inert: panels read this to drop their focus boundary and their focus requests, switch their BackHandler off, and
 * ignore clicks, taps and the tap catcher, so everything reaches the grid underneath.
 */
internal val LocalPanelClosing = staticCompositionLocalOf { false }

/** Values read in the layer phase and between effects. Plain holder, not state. */
private class PanelMotion<T : Any> {
    var animate = false

    /** The source's window bounds, taken when the panel opened, or null: it then scales around its own centre. */
    var source: Rect? = null

    /** The panel box's window bounds, from its last layout. */
    var panel: Rect? = null

    /** The last content that was open. Shown, frozen, while the panel closes. */
    var last: T? = null

    /** The panel is open, or its closing animation is still running. */
    var alive = false
}

/**
 * Opens and closes a panel with a short grow-from-source and shrink-back. [state] is the panel's content data, or
 * null when it is closed; the caller changes it at once and the animation never delays input.
 *
 * The content is always the SAME call in the same place: while open it gets [state]; when [state] becomes null it
 * keeps getting the last one, frozen, until the closing animation ends, and then it is dropped. There is no frame
 * with neither: the decision is taken in the composition that sees the null. While it closes, [LocalPanelClosing] is
 * true and the content is inert (see there); it is also hidden from accessibility and cannot be entered by focus.
 *
 * Only the panel's own box moves: [content] gets a modifier to put on that box (outside its background and padding),
 * and it scales and fades from the source's bounds to its place. Only the layer phase changes per frame: no
 * recomposition, no relayout, and nothing runs at rest. Pressing again mid-animation reverses from the current value.
 *
 * [source] is read when the panel opens: the window bounds of the tile or icon it comes from, or null when unknown.
 * [immediateClose] is read when it closes: true drops the panel at once (an app is starting). Follows "Menús"
 * ([LocalMenuAnimations]); off, the panel appears and goes at once.
 */
@Composable
internal fun <T : Any> PanelTransition(
    state: T?,
    source: () -> Rect?,
    immediateClose: () -> Boolean = { false },
    content: @Composable (T, Modifier) -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val motion = remember { PanelMotion<T>() }
    // Written when the closing animation ends, so the composition drops the content.
    var finished by remember { mutableIntStateOf(0) }
    val menuAnimations = LocalMenuAnimations.current
    val open = state != null
    // On each change of open/closed, in composition, so the first frame already knows what to do.
    remember(open) {
        if (open) {
            motion.animate = menuAnimations()
            motion.source = source()
            motion.panel = null
            motion.alive = true
        } else {
            // Animated only if it was shown, menus animate and no app is starting.
            val skip = immediateClose()
            motion.alive = motion.alive && motion.animate && menuAnimations() && !skip
        }
        open
    }
    if (state != null) motion.last = state
    LaunchedEffect(open) {
        if (open) {
            if (motion.animate) {
                progress.animateTo(1f, tween(PANEL_OPEN_DURATION_MS, easing = LinearOutSlowInEasing))
            } else {
                progress.snapTo(1f)
            }
        } else if (motion.alive) {
            progress.animateTo(0f, tween(PANEL_CLOSE_DURATION_MS, easing = FastOutLinearInEasing))
            motion.alive = false
            motion.last = null
            progress.snapTo(0f)
            finished += 1
        } else {
            motion.last = null
            progress.snapTo(0f)
        }
    }
    // Reads `finished` so that the end of the animation recomposes this and drops the content.
    @Suppress("UNUSED_VARIABLE") val dropped = finished
    val shown = state ?: if (motion.alive) motion.last else null
    if (shown != null) {
        val closing = state == null
        val panelModifier = remember(motion, progress) {
            Modifier
                // Before the layer, so the bounds are the panel's own, not the animated ones.
                .onGloballyPositioned { motion.panel = it.boundsInWindow() }
                .graphicsLayer { applyProgress(if (motion.animate) progress.value else 1f, motion) }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (closing) Modifier.blockFocusEntry(blocked = true).clearAndSetSemantics { } else Modifier),
        ) {
            CompositionLocalProvider(LocalPanelClosing provides closing) {
                content(shown, panelModifier)
            }
        }
    }
}

/**
 * [progress] 0 = at the source and transparent, 1 = in place. With a known source the box starts about the source's
 * size and centred on it; without one it starts at [PANEL_FALLBACK_SCALE] around its own centre.
 */
private fun GraphicsLayerScope.applyProgress(progress: Float, motion: PanelMotion<*>) {
    val from = motion.source
    val panel = motion.panel
    val start: Float
    if (from != null && panel != null && panel.width > 0f && panel.height > 0f) {
        start = min(from.width / panel.width, from.height / panel.height).coerceIn(PANEL_MIN_START_SCALE, PANEL_FALLBACK_SCALE)
        translationX = (from.center.x - panel.center.x) * (1f - progress)
        translationY = (from.center.y - panel.center.y) * (1f - progress)
    } else {
        start = PANEL_FALLBACK_SCALE
        translationX = 0f
        translationY = 0f
    }
    val scale = start + (1f - start) * progress
    scaleX = scale
    scaleY = scale
    alpha = progress
    transformOrigin = TransformOrigin.Center
}
