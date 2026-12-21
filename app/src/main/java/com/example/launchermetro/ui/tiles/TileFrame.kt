package com.example.launchermetro.ui.tiles

import com.example.launchermetro.ui.navigation.navSoundOnFocus
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import kotlin.math.ceil

/**
 * Holds a tile's layout coordinates. Window bounds are read on demand, only on long press. The
 * anchor is a plain holder, not state, so placing a tile never schedules a recomposition.
 */
private class TileAnchor {
    private var coordinates: LayoutCoordinates? = null

    /** Created once per anchor, so the modifier does not allocate a lambda per recomposition. */
    val onPlaced: (LayoutCoordinates) -> Unit = { coordinates = it }

    /** Unscaled window bounds of the tile, or [Rect.Zero] before its first placement. */
    fun windowBounds(): Rect = coordinates?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero
}

/**
 * Flat frame shared by all tiles, with the corners of [LocalTileCorner]: background, focus scale, focus or move outline,
 * focus requester, and click and long-press handling. [content] is drawn on top, inside the tile.
 * Scale and the grid's [TileEffects] are read in the layer phase, not composition, so animation and scroll
 * frames skip recomposition.
 *
 * The background is the solid [background], or [backgroundBrush] when it is set (see [tileGradient]).
 * Either is drawn inside the tile's one layer, so it scales, slides and fades with the rest.
 *
 * [onLongClick] receives the tile's unscaled window bounds, read at the moment of the long press.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun TileFrame(
    width: Dp,
    height: Dp,
    background: Color,
    colors: TileColors,
    onClick: () -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: () -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean,
    modifier: Modifier = Modifier,
    backgroundBrush: Brush? = null,
    /** When set, a click calls it with the tile's window bounds, read at the click, instead of [onClick]. */
    onClickBounds: ((bounds: Rect) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val anchor = remember { TileAnchor() }
    val click: () -> Unit = remember(onClick, onClickBounds, anchor) {
        if (onClickBounds == null) onClick else ({ onClickBounds(anchor.windowBounds()) })
    }
    val effects = LocalTileEffects.current
    val longClick: () -> Unit = remember(onLongClick, anchor) { { onLongClick(anchor.windowBounds()) } }
    var focused by remember { mutableStateOf(false) }
    val corner = LocalTileCorner.current
    val clip = remember(corner) { tileClipFor(corner) }
    val targetScale = when {
        moving -> TILE_MOVING_SCALE
        focused -> TILE_FOCUS_SCALE
        else -> TILE_REST_SCALE
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = TILE_FOCUS_DURATION_MS, easing = LinearEasing),
        label = "tileFocusScale",
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { state ->
                focused = state.isFocused
                effects?.onFocusChanged(state.isFocused)
                if (state.isFocused) onFocused()
            }
            .navSoundOnFocus()
            // Exact size, reported to the parent: a long tile is 2 cells + gutter wide, and every
            // modifier below (focus, bounds, scale, click, outline) works on that full rect.
            .size(width, height)
            // Before graphicsLayer: the anchor sees the layout rect, not the animated scale.
            .onPlaced(anchor.onPlaced)
            // Before graphicsLayer too: the focus target keeps the layout rect, so scrolling to the focused tile and
            // D-pad search use the tile's real place and size while it is drawn differently (edge effect or move).
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = click,
                onLongClick = longClick,
            )
            // One layer per tile: focus scale, right-edge effect and move slide are combined here. Without an
            // edge effect or a slide (effects is null) only the scale is read and set.
            .graphicsLayer {
                val current = scale
                if (effects == null) {
                    scaleX = current
                    scaleY = current
                    return@graphicsLayer
                }
                // The moving tile is always shown. A focused tile does take part, outline included: with the D-pad it
                // is the very tile that comes in from the edge.
                val shown = if (moving) 1f else effects.shownAmount()
                val slide = effects.slide()
                edgeFade(shown, current)
                translationX = slide.x
                translationY = slide.y
                entranceFade(effects.entranceAmount())
            }
            // Background and content in one node. While the tile changes size, both are clipped to the animated frame:
            // the content stays at its final size, so text and icons are revealed, never stretched. At rest the frame
            // is null and this is a plain background.
            .drawWithContent {
                val frame = effects?.frame(size)
                if (clip != null) {
                    // Rounded: background and content are both clipped to the frame, or to the tile at rest.
                    val area = frame ?: size
                    clipPath(clip.pathFor(area, corner.toPx())) {
                        drawTileBackground(backgroundBrush, background, area)
                        this@drawWithContent.drawContent()
                    }
                } else if (frame == null) {
                    drawTileBackground(backgroundBrush, background, size)
                    drawContent()
                } else {
                    clipRect(right = frame.width, bottom = frame.height) {
                        // The background covers the whole frame, also when it is larger than the final size (reducing);
                        // the gradient keeps its colors and is clamped past its end. Nothing here clips to the layout size.
                        drawTileBackground(backgroundBrush, background, frame)
                        this@drawWithContent.drawContent()
                    }
                }
            }
            // Over the content, inside the tile's edge. Always in the chain, but it draws only on a focused or moving
            // tile. Focus is read in the draw phase.
            .drawWithCache {
                val width = ceil((if (moving) TILE_MOVING_BORDER_WIDTH else TILE_FOCUS_BORDER_WIDTH).toPx())
                val alpha = if (moving) TILE_MOVING_OUTLINE_ALPHA else TILE_FOCUS_OUTLINE_ALPHA
                val color = colors.focusBorder.copy(alpha = alpha)
                val innerWidth = ceil((if (moving) TILE_MOVING_INNER_WIDTH else TILE_FOCUS_INNER_WIDTH).toPx())
                val innerColor = if (moving) TILE_MOVING_INNER_COLOR else TILE_FOCUS_INNER_COLOR
                val radius = corner.toPx()
                onDrawWithContent {
                    drawContent()
                    if (moving || focused) {
                        // The selection follows the frame while the tile changes size.
                        drawSelection(effects?.frame(size) ?: size, width, color, innerWidth, innerColor, radius)
                    }
                }
            },
        content = content,
    )
}

/**
 * Icon square of a tile, centered on both axes in the space above the label band. Normally it is
 * [TILE_ICON_SIZE_FRACTION] of the height, centered on the tile, so 3 and 4 cells are unchanged. When that
 * square would reach the label band (5 cells), it is centered in the space above the band instead, and
 * shrinks to fit there. Short and long tiles use the same rule, so they keep the same icon size.
 */
@Composable
internal fun TileIconArea(height: Dp, content: @Composable (iconSize: Dp) -> Unit) {
    val full = height * TILE_ICON_SIZE_FRACTION
    val regionBottom = height - TILE_LABEL_BAND - ICON_LABEL_GAP
    if ((height + full) / 2f <= regionBottom) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            content(full)
        }
    } else {
        Box(
            modifier = Modifier.fillMaxSize().padding(bottom = height - regionBottom),
            contentAlignment = Alignment.Center,
        ) {
            content(minOf(full, regionBottom))
        }
    }
}

/**
 * Runs [content] with font scale 1, so sp sizes equal the dp sizes derived from the tile height, whatever
 * the system font scale (same rule as the clock tile). The density is remembered per density.
 */
@Composable
internal fun BoxScope.FixedFontScale(content: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current
    val fixedScaleDensity = remember(density) { Density(density.density, fontScale = 1f) }
    CompositionLocalProvider(LocalDensity provides fixedScaleDensity) {
        content()
    }
}

/**
 * Small one-line label in the bottom-left corner of a tile, ellipsized, with a tight line box.
 * Placed inside the tile's [BoxScope].
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun BoxScope.TileLabel(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        style = TILE_LABEL_STYLE,
        textAlign = TextAlign.Start,
        maxLines = TILE_LABEL_MAX_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(horizontal = TILE_LABEL_PADDING_HORIZONTAL, vertical = TILE_LABEL_PADDING_VERTICAL),
    )
}

/** The tile's flat background, or its gradient when [brush] is set. It fills the rectangle; the caller clips it. */
private fun DrawScope.drawTileBackground(brush: Brush?, color: Color, area: Size) {
    if (brush != null) drawRect(brush, size = area) else drawRect(color, size = area)
}

/**
 * Selection of a tile or slot: two flat lines inside [area], the light one outside ([outerWidth], [outer]) and
 * a dark one right inside it ([innerWidth], [inner]), so it shows on white and on dark. Both strokes stay inside the area.
 * With a corner [radius] both follow it, concentric with the tile's own corner; at 0 they are square.
 */
internal fun DrawScope.drawSelection(
    area: Size,
    outerWidth: Float,
    outer: Color,
    innerWidth: Float,
    inner: Color,
    radius: Float = 0f,
) {
    drawFrameLine(outer, outerWidth / 2f, area, outerWidth, radius)
    drawFrameLine(inner, outerWidth + innerWidth / 2f, area, innerWidth, radius)
}

/** One line of [drawSelection], its center [inset] from the edges of [area]. */
private fun DrawScope.drawFrameLine(color: Color, inset: Float, area: Size, width: Float, radius: Float) {
    val topLeft = Offset(inset, inset)
    val size = Size(area.width - 2f * inset, area.height - 2f * inset)
    val rounded = (radius - inset).coerceAtLeast(0f)
    if (rounded > 0f) {
        drawRoundRect(color, topLeft = topLeft, size = size, cornerRadius = CornerRadius(rounded), style = Stroke(width))
    } else {
        drawRect(color, topLeft = topLeft, size = size, style = Stroke(width))
    }
}

/** [TileFrame.onClick] for tiles that use onClickBounds instead. */
internal val NoTileClick: () -> Unit = {}
