package com.example.launchermetro.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// AGENTS.md §4 (user, 2026-12-18): diagonal gradient, lighter top-left, darker bottom-right.
private const val LIGHTEN_FRACTION = 0.35f
private const val DARKEN_FRACTION = 0.60f

// Built once; indexed with the same clamp as backgroundColorFor.
private val BackgroundBrushes: List<Brush> = BackgroundOptions.map(::diagonalBrush)

private fun diagonalBrush(base: Color): Brush =
    Brush.linearGradient(
        colors = listOf(
            lerp(base, Color.White, LIGHTEN_FRACTION),
            base,
            lerp(base, Color.Black, DARKEN_FRACTION),
        ),
        start = Offset.Zero,
        end = Offset.Infinite,
    )

// Out-of-range indices are clamped into BackgroundOptions.
fun backgroundBrushFor(index: Int): Brush =
    BackgroundBrushes[index.coerceIn(0, BackgroundBrushes.lastIndex)]

// Unshared copy for drawing off the main thread: a Brush caches its shader and is not thread-safe.
internal fun newBackgroundBrush(index: Int): Brush = diagonalBrush(backgroundColorFor(index))
