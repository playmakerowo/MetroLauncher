package com.example.launchermetro.ui.navigation

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Constraints

/** Android TV (and any leanback device) always stays in landscape; only other devices have a portrait mode. */
internal fun isAndroidTv(context: Context): Boolean =
    context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

/**
 * True when the window is taller than wide and the device is not Android TV (REQ-85g). The window shape, not the
 * display rotation, so split-screen counts. The activity is recreated whenever the shape changes, so callers may
 * treat it as fixed for one activity instance.
 */
@Composable
internal fun isPortraitWindow(): Boolean {
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    return configuration.screenHeightDp > configuration.screenWidthDp && !isAndroidTv(context)
}

/**
 * Lays the content out at its natural size and scales it down, uniformly, only when it is wider than [maxWidthPx].
 * At or under that width it is a plain placement, so landscape is not touched. Pointer input, focus and window
 * bounds follow the scale.
 */
internal fun Modifier.shrinkToWidth(maxWidthPx: Int): Modifier = layout { measurable, _ ->
    val placeable = measurable.measure(Constraints())
    if (maxWidthPx <= 0 || placeable.width <= maxWidthPx) {
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    } else {
        val scale = maxWidthPx.toFloat() / placeable.width
        layout(maxWidthPx, (placeable.height * scale).toInt()) {
            placeable.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}
