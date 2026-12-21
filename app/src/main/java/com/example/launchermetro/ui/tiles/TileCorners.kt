package com.example.launchermetro.ui.tiles

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Corner radius of the home grid squares (AGENTS.md §4 "Bordes"). Provided by the grids only, so tiles drawn in panels
 * keep the default and stay square. Static: it changes only from the settings menu.
 */
internal val LocalTileCorner = staticCompositionLocalOf { 0.dp }

/** Rounded outline of one tile, built again only when the drawn size or the radius changes. Plain holder, draw phase only. */
internal class TileClip {
    private val path = Path()
    private var size = Size.Unspecified
    private var radius = 0f

    fun pathFor(newSize: Size, newRadius: Float): Path {
        if (newSize != size || newRadius != radius) {
            size = newSize
            radius = newRadius
            path.rewind()
            path.addRoundRect(RoundRect(0f, 0f, newSize.width, newSize.height, CornerRadius(newRadius)))
        }
        return path
    }
}

/** The clip for [corner], or null for square tiles, which draw exactly as without the setting. */
internal fun tileClipFor(corner: Dp): TileClip? = if (corner > 0.dp) TileClip() else null
