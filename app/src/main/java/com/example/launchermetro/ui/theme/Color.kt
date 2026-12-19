package com.example.launchermetro.ui.theme

import androidx.compose.ui.graphics.Color

// All hex values below are PLACEHOLDERS until the user confirms them (AGENTS.md §7 Q5).

val MetroBlue = Color(0xFF1E5BB8) // PLACEHOLDER until user confirms hex (default background)
val AccentBlue = Color(0xFF0078D7) // PLACEHOLDER until user confirms hex
val AccentPurple = Color(0xFF6A2C91) // PLACEHOLDER until user confirms hex (púrpura)
val AccentGreen = Color(0xFF2E8B3E) // PLACEHOLDER until user confirms hex
val AccentLightBlue = Color(0xFF3FA9F5) // PLACEHOLDER until user confirms hex (celeste)
val AccentRed = Color(0xFFD13438) // PLACEHOLDER until user confirms hex
val AccentYellow = Color(0xFFF2C811) // PLACEHOLDER until user confirms hex

// Selectable solid backgrounds. Index 0 is the default (MetroBlue).
val BackgroundOptions: List<Color> = listOf(
    MetroBlue,
    AccentPurple,
    AccentGreen,
    AccentRed,
    AccentYellow,
    AccentLightBlue,
    AccentBlue,
)

// Out-of-range indices are clamped into BackgroundOptions.
fun backgroundColorFor(index: Int): Color =
    BackgroundOptions[index.coerceIn(0, BackgroundOptions.lastIndex)]
