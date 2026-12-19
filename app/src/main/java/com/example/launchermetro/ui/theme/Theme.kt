package com.example.launchermetro.ui.theme

import androidx.compose.runtime.Composable
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

// Metro is a fixed-palette look: one scheme regardless of system dark mode.
// Built once at class load, not per recomposition.
@OptIn(ExperimentalTvMaterial3Api::class)
private val MetroColorScheme = darkColorScheme(
    primary = AccentBlue,
    secondary = AccentLightBlue,
    tertiary = AccentYellow,
    background = MetroBlue,
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LauncherMetroTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MetroColorScheme,
        typography = Typography,
        content = content
    )
}
