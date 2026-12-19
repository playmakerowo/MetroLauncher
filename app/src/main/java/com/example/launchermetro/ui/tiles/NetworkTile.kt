package com.example.launchermetro.ui.tiles

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.example.launchermetro.R
import com.example.launchermetro.data.NetworkEntry
import com.example.launchermetro.data.NetworkState
import com.example.launchermetro.data.NetworkType

/** Resource of the connection type's name. */
@StringRes
private fun typeLabelRes(type: NetworkType): Int = when (type) {
    NetworkType.WIFI -> R.string.network_wifi
    NetworkType.ETHERNET -> R.string.network_ethernet
    NetworkType.MOBILE -> R.string.network_mobile
    NetworkType.OTHER -> R.string.network_other
    NetworkType.NONE -> R.string.network_none
}

/**
 * Connection block (2x1): an icon drawn by code, the connection type and "Con internet" / "Sin internet", with
 * the small label "Red" in the bottom-left corner. [state] is a provider read inside this tile only, so a
 * network change recomposes this tile and no other. Sizes follow the tile height, font scale 1.
 */
@Composable
internal fun NetworkTile(
    width: Dp,
    height: Dp,
    state: () -> NetworkState,
    colors: TileColors,
    onClick: () -> Unit,
    onLongClick: (bounds: Rect) -> Unit,
    onFocused: (key: String) -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    val key = NetworkEntry.key
    val onFocus: () -> Unit = remember(key, onFocused) { { onFocused(key) } }
    val ink = remember { gradientLabelColor(NETWORK_TILE_BACKGROUND) }
    val current = state()
    val label = stringResource(R.string.block_network)
    val typeText = stringResource(typeLabelRes(current.type))
    val internetText = stringResource(
        if (current.internet) R.string.network_with_internet else R.string.network_without_internet,
    )
    val measurer = rememberTextMeasurer()
    val typeFactor = rememberLineFactor(typeText, measurer)
    val internetFactor = rememberLineFactor(internetText, measurer)
    TileFrame(
        width = width,
        height = height,
        background = NETWORK_TILE_BACKGROUND,
        colors = colors,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocused = onFocus,
        focusRequester = focusRequester,
        moving = moving,
        modifier = modifier,
        backgroundBrush = remember { tileGradient(NETWORK_TILE_BACKGROUND) },
    ) {
        FixedFontScale {
            val inset = height * BLOCK_INSET_FRACTION
            // The content stays above the label band, centered in the space left.
            val bottom = TILE_LABEL_BAND + ICON_LABEL_GAP
            val region = height - bottom - inset
            // Both lines in their taller boxes (see rememberLineFactor) must fit the region; otherwise they shrink.
            val wanted = height.value * (NETWORK_TYPE_TEXT_FRACTION * typeFactor + NETWORK_INTERNET_TEXT_FRACTION * internetFactor)
            val textScale = minOf(1f, region.value / wanted)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = TILE_LABEL_PADDING_HORIZONTAL, top = inset, end = inset, bottom = bottom),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(modifier = Modifier.size(region * NETWORK_ICON_FRACTION)) {
                    drawNetworkGlyph(current.type, ink)
                }
                Spacer(modifier = Modifier.width(height * NETWORK_TEXT_GAP_FRACTION))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    NetworkText(
                        text = typeText,
                        size = (height.value * NETWORK_TYPE_TEXT_FRACTION * textScale).sp,
                        color = ink,
                        lineFactor = typeFactor,
                    )
                    NetworkText(
                        text = internetText,
                        size = (height.value * NETWORK_INTERNET_TEXT_FRACTION * textScale).sp,
                        color = ink,
                        lineFactor = internetFactor,
                    )
                }
            }
            TileLabel(text = label, color = ink)
        }
    }
}

/** Square glyph of the connection type, flat strokes in [ink]. "Sin conexión" is the Wi-Fi fan with a slash. */
private fun DrawScope.drawNetworkGlyph(type: NetworkType, ink: Color) {
    val edge = size.minDimension
    val line = edge * NETWORK_GLYPH_STROKE_FRACTION
    val stroke = Stroke(width = line, cap = StrokeCap.Butt)
    when (type) {
        NetworkType.WIFI, NetworkType.NONE -> {
            drawWifiFan(edge, line, ink)
            if (type == NetworkType.NONE) {
                drawLine(ink, Offset(edge * 0.1f, edge * 0.05f), Offset(edge * 0.9f, edge * 0.95f), strokeWidth = line)
            }
        }
        NetworkType.ETHERNET -> {
            // Socket: a frame with three contacts inside and a latch notch below.
            drawRect(ink, topLeft = Offset(edge * 0.15f, edge * 0.2f), size = Size(edge * 0.7f, edge * 0.5f), style = stroke)
            for (index in 0..2) {
                val x = edge * (0.3f + index * 0.17f)
                drawRect(ink, topLeft = Offset(x, edge * 0.3f), size = Size(line, edge * 0.2f))
            }
            drawRect(ink, topLeft = Offset(edge * 0.4f, edge * 0.7f), size = Size(edge * 0.2f, edge * 0.12f))
        }
        NetworkType.MOBILE -> {
            // Four bars of growing height.
            val bar = edge * 0.15f
            for (index in 0..3) {
                val barHeight = edge * (0.25f + index * 0.2f)
                drawRect(ink, topLeft = Offset(edge * 0.08f + index * edge * 0.23f, edge * 0.9f - barHeight), size = Size(bar, barHeight))
            }
        }
        NetworkType.OTHER -> {
            // Globe: circle, meridian and equator.
            val radius = edge * 0.4f
            val center = Offset(edge / 2f, edge / 2f)
            drawCircle(ink, radius = radius, center = center, style = stroke)
            drawLine(ink, Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), strokeWidth = line)
            drawLine(ink, Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), strokeWidth = line)
        }
    }
}

/** Three arcs and a dot, pointing up, fitted in the square of side [edge]. */
private fun DrawScope.drawWifiFan(edge: Float, line: Float, ink: Color) {
    val origin = Offset(edge / 2f, edge * 0.85f)
    for (index in 1..3) {
        val radius = edge * WIFI_ARC_STEP * index
        drawArc(
            color = ink,
            startAngle = WIFI_START_ANGLE,
            sweepAngle = WIFI_SWEEP_ANGLE,
            useCenter = false,
            topLeft = Offset(origin.x - radius, origin.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = line),
        )
    }
    drawCircle(ink, radius = line, center = origin)
}

private const val WIFI_START_ANGLE = 225f
private const val WIFI_SWEEP_ANGLE = 90f

/** Radius step of the Wi-Fi arcs as a share of the glyph edge: three arcs stay inside the square. */
private const val WIFI_ARC_STEP = 0.22f

private val CenteredLine = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/**
 * One line of the network block. Unlike the clock's text it is ellipsized: a long translation ("Datos móviles" in
 * German or Russian) is cut at the end of its column and never runs out of the tile.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NetworkText(text: String, size: TextUnit, color: Color, lineFactor: Float) {
    Text(
        text = text,
        color = color,
        style = TextStyle(
            fontFamily = TILE_LABEL_FONT_FAMILY,
            fontSize = size,
            lineHeight = size * lineFactor,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = if (lineFactor > 1f) CenteredLine else null,
        ),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}
