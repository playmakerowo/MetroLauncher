package com.example.launchermetro.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Opaque flat cover drawn above the whole launcher while a translucent system screen (default home app) is in
 * front, so the grid and panels do not show through it. Not focusable and has no key or pointer handling, so it
 * never takes focus. Compose it only while [visible]: nothing exists at rest.
 */
@Composable
internal fun SystemScreenCover(visible: Boolean) {
    if (visible) {
        Box(Modifier.fillMaxSize().background(SYSTEM_SCREEN_COVER_COLOR))
    }
}
