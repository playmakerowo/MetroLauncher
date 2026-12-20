package com.example.launchermetro.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import com.example.launchermetro.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Ids are persisted: do not rename them. The name is a string resource, shown in the current language.
enum class SuggestedWallpaper(val id: String, @StringRes val nameRes: Int) {
    WAVES("waves", R.string.wallpaper_waves),
    MOUNTAINS("mountains", R.string.wallpaper_mountains),
    DUNES("dunes", R.string.wallpaper_dunes),
    NIGHT("night", R.string.wallpaper_night),
    FOREST("forest", R.string.wallpaper_forest),
    AURORA("aurora", R.string.wallpaper_aurora),
    FACETS("facets", R.string.wallpaper_facets);

    companion object {
        fun fromId(id: String?): SuggestedWallpaper? = entries.firstOrNull { it.id == id }
    }
}

// Paths and brushes are rebuilt only when the size or the wallpaper changes.
// For previews; the full-screen background uses rootBackground.
fun Modifier.suggestedWallpaper(wallpaper: SuggestedWallpaper): Modifier = drawWithCache {
    if (size.isEmpty()) {
        onDrawBehind { }
    } else {
        onDrawBehind(suggestedWallpaperDrawing(wallpaper, size))
    }
}

// Builds its own paths and brush, so each result can be used on a different thread.
internal fun suggestedWallpaperDrawing(
    wallpaper: SuggestedWallpaper,
    sceneSize: Size,
): DrawScope.() -> Unit {
    val background = paletteFor(wallpaper).toBrush(sceneSize)
    val layers = layersFor(wallpaper, sceneSize)
    return {
        clipRect {
            drawRect(brush = background)
            for (i in layers.indices) {
                val layer = layers[i]
                drawPath(path = layer.path, color = layer.color, style = layer.style)
            }
        }
    }
}

// region Palettes: derived from Color.kt tokens, so they follow the final hex values.

private const val MID_STOP = 0.45f

private class ScenePalette(val light: Color, val mid: Color, val dark: Color) {
    fun toBrush(size: Size): Brush = Brush.linearGradient(
        0f to light,
        MID_STOP to mid,
        1f to dark,
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
}

private const val LIGHT_SHADE = 0.15f
private const val MID_SHADE = 0.35f
private const val DARK_SHADE = 0.60f
private const val NIGHT_LIGHT_SHADE = 0.35f
private const val NIGHT_MID_SHADE = 0.55f
private const val NIGHT_DARK_SHADE = 0.75f
private const val PINE_SHADE = 0.70f
private const val WARM_LIGHT_SHADE = 0.28f
private const val EVEN_MIX = 0.5f

private fun Color.shaded(fraction: Float): Color = lerp(this, Color.Black, fraction)

private val Teal = lerp(AccentBlue, AccentGreen, EVEN_MIX)
private val Sand = lerp(AccentYellow, AccentRed, EVEN_MIX)
private val Dusk = lerp(AccentRed, AccentPurple, EVEN_MIX)

private val WavesPalette = ScenePalette(
    light = Teal.shaded(LIGHT_SHADE),
    mid = Teal.shaded(MID_SHADE),
    dark = Teal.shaded(DARK_SHADE),
)
private val MountainsPalette = ScenePalette(
    light = Dusk.shaded(LIGHT_SHADE),
    mid = AccentPurple.shaded(MID_SHADE),
    dark = MetroBlue.shaded(DARK_SHADE),
)
private val DunesPalette = ScenePalette(
    light = Sand.shaded(WARM_LIGHT_SHADE),
    mid = Sand.shaded(MID_SHADE),
    dark = AccentRed.shaded(DARK_SHADE),
)
private val NightPalette = ScenePalette(
    light = MetroBlue.shaded(NIGHT_LIGHT_SHADE),
    mid = MetroBlue.shaded(NIGHT_MID_SHADE),
    dark = MetroBlue.shaded(NIGHT_DARK_SHADE),
)
private val ForestPalette = ScenePalette(
    light = AccentBlue.shaded(NIGHT_LIGHT_SHADE),
    mid = Teal.shaded(NIGHT_MID_SHADE),
    dark = Teal.shaded(NIGHT_DARK_SHADE),
)
private val AuroraPalette = ScenePalette(
    light = Teal.shaded(NIGHT_LIGHT_SHADE),
    mid = MetroBlue.shaded(NIGHT_MID_SHADE),
    dark = AccentPurple.shaded(NIGHT_DARK_SHADE),
)
private val FacetsPalette = ScenePalette(
    light = MetroBlue.shaded(LIGHT_SHADE),
    mid = lerp(MetroBlue, AccentPurple, EVEN_MIX).shaded(MID_SHADE),
    dark = AccentPurple.shaded(DARK_SHADE),
)

private fun paletteFor(wallpaper: SuggestedWallpaper): ScenePalette = when (wallpaper) {
    SuggestedWallpaper.WAVES -> WavesPalette
    SuggestedWallpaper.MOUNTAINS -> MountainsPalette
    SuggestedWallpaper.DUNES -> DunesPalette
    SuggestedWallpaper.NIGHT -> NightPalette
    SuggestedWallpaper.FOREST -> ForestPalette
    SuggestedWallpaper.AURORA -> AuroraPalette
    SuggestedWallpaper.FACETS -> FacetsPalette
}

// endregion

// region Layers: translucent, so the diagonal gradient stays visible through every shape.

private class SceneLayer(val path: Path, val color: Color, val style: DrawStyle = Fill)

private val SoftShadow = Color.Black.copy(alpha = 0.14f)
private val DeepShadow = Color.Black.copy(alpha = 0.26f)
private val SoftLight = Color.White.copy(alpha = 0.05f)
private val LineLight = Color.White.copy(alpha = 0.12f)
private val StarLight = Color.White.copy(alpha = 0.40f)
private val AuroraGreen = AccentGreen.copy(alpha = 0.30f)
private val AuroraBlue = AccentLightBlue.copy(alpha = 0.16f)
private val FarPine = Teal.copy(alpha = 0.35f)
private val NearPine = AccentGreen.shaded(PINE_SHADE)
// Craft: low-contrast blue-green greys so they never compete with tiles; the beam is flat white.
private val SatelliteColor = lerp(Teal, Color.White, 0.18f)
private val UfoHull = lerp(Teal, Color.White, 0.22f)
private val UfoDome = lerp(Teal, Color.White, 0.34f).copy(alpha = 0.55f)
private val UfoLight = lerp(Teal, Color.White, 0.60f)
private val UfoBeam = Color.White.copy(alpha = 0.14f)
private val CowBody = lerp(Teal, Color.White, 0.42f)
private val CowPatch = lerp(Teal, Color.Black, 0.35f)
private val AlienColor = lerp(AccentGreen, Color.White, 0.55f)
private val AlienEye = Color.Black.copy(alpha = 0.70f)
// Ship: silver faces slightly lighter than the UFO hull; the notch is a dark inward facet.
private val ShipLight = lerp(Teal, Color.White, 0.36f)
private val ShipMid = lerp(Teal, Color.White, 0.28f)
private val ShipNotch = lerp(Teal, Color.Black, 0.50f)
private val ShipThruster = lerp(AccentLightBlue, Color.White, 0.40f)
private val ShipGlowOuter = AccentLightBlue.copy(alpha = 0.12f)
private val ShipGlowInner = AccentLightBlue.copy(alpha = 0.20f)
// Radio structures: between the far pines and the UFO hull in lightness.
private val RadioStrut = lerp(Teal, Color.White, 0.20f)
private val RadioDish = lerp(Teal, Color.White, 0.08f)
private val RadioLight = AccentRed.copy(alpha = 0.70f)
// Pyramid, asleep: muted golden ochre; the left face is lighter gold, the right darker orange-brown.
private val PyramidFront = lerp(AccentYellow, Sand, 0.40f).shaded(0.10f)
private val PyramidSide = Sand.shaded(0.30f)
private val PyramidPatchLight = lerp(AccentYellow, Color.White, 0.35f).copy(alpha = 0.70f)
private val PyramidPatchDark = Sand.shaded(0.55f)
private val PyramidLid = Color.Black.copy(alpha = 0.55f)
private val PyramidDot = Color.White.copy(alpha = 0.85f)
private val WispColor = lerp(AccentYellow, Color.White, 0.30f).copy(alpha = 0.70f)
// Legs: opaque pale blue-grey, cooler and lighter than the body.
private val PyramidLeg = lerp(Teal, Color.White, 0.60f).copy(alpha = 1f)
// Treehouse and campfire: warm accents, softer than the tiles; greens and browns for the tree.
private val TreeTrunkColor = Sand.shaded(0.55f)
private val CabinWallColor = Sand.shaded(0.62f)
private val CabinRoofColor = Sand.shaded(0.48f)
private val CabinDarkColor = Sand.shaded(0.78f)
private val CabinWindowColor = AccentYellow.copy(alpha = 0.85f)
private val FlameOuter = lerp(AccentRed, AccentYellow, 0.40f).copy(alpha = 0.90f)
private val FlameMid = lerp(AccentYellow, AccentRed, 0.25f).copy(alpha = 0.90f)
private val FlameInner = lerp(AccentYellow, Color.White, 0.55f).copy(alpha = 0.90f)

private const val LINE_WIDTH_FRACTION = 0.004f
private const val MIN_LINE_WIDTH_PX = 1f

private const val STAR_SEED = 8
private const val FOREST_STAR_SEED = 21
private const val STAR_COUNT = 70
private const val STAR_AREA_HEIGHT = 0.70f
private const val STAR_MIN_FRACTION = 0.0018f
private const val STAR_MAX_FRACTION = 0.0042f
private const val STAR_MIN_PX = 1f

// Heights are fractions of the total height, evenly spaced from the left to the right edge.
private val WaveBack = floatArrayOf(0.70f, 0.60f, 0.74f, 0.62f, 0.68f)
private val WaveFront = floatArrayOf(0.86f, 0.92f, 0.78f, 0.88f, 0.76f)
private val WaveLineHigh = floatArrayOf(0.80f, 0.64f, 0.82f, 0.58f, 0.70f)
private val WaveLineLow = floatArrayOf(0.74f, 0.88f, 0.70f, 0.84f, 0.62f)

private val DuneBack = floatArrayOf(0.62f, 0.54f, 0.68f, 0.58f)
private val DuneMiddle = floatArrayOf(0.70f, 0.82f, 0.66f, 0.78f)
private val DuneFront = floatArrayOf(0.94f, 0.80f, 0.92f)

private val NightHills = floatArrayOf(0.86f, 0.78f, 0.88f, 0.80f, 0.84f)

private val AuroraHighTop = floatArrayOf(0.30f, 0.14f, 0.28f, 0.10f, 0.22f)
private val AuroraHighBottom = floatArrayOf(0.48f, 0.36f, 0.52f, 0.32f, 0.46f)
private val AuroraLowTop = floatArrayOf(0.44f, 0.30f, 0.46f, 0.26f, 0.38f)
private val AuroraLowBottom = floatArrayOf(0.62f, 0.54f, 0.68f, 0.50f, 0.60f)
private val AuroraHills = floatArrayOf(0.82f, 0.88f, 0.78f, 0.86f)

// Pines as triples: x (fraction of width), height (fraction of total height, from the bottom
// edge), width (fraction of total height). Fixed table, so every draw is identical.
private val ForestFar = floatArrayOf(
    0.02f, 0.20f, 0.08f,  0.09f, 0.15f, 0.06f,  0.15f, 0.24f, 0.10f,
    0.24f, 0.17f, 0.07f,  0.31f, 0.22f, 0.09f,  0.40f, 0.14f, 0.06f,
    0.47f, 0.25f, 0.10f,  0.57f, 0.18f, 0.07f,  0.64f, 0.23f, 0.09f,
    0.74f, 0.15f, 0.06f,  0.81f, 0.21f, 0.09f,  0.90f, 0.17f, 0.07f,
    0.97f, 0.24f, 0.10f,
)
// Pines in front of the antennas (0.30, 0.54) and of the treehouse strip (0.63, 0.70) are removed.
private val ForestNear = floatArrayOf(
    0.00f, 0.12f, 0.10f,  0.06f, 0.19f, 0.12f,  0.14f, 0.10f, 0.08f,
    0.21f, 0.16f, 0.11f,  0.37f, 0.20f, 0.13f,  0.46f, 0.12f, 0.09f,
    0.79f, 0.13f, 0.09f,  0.86f, 0.18f, 0.12f,  0.94f, 0.11f, 0.09f,
)
// Each pine is three overlapping triangles: tier top and bottom as fractions of the tree height,
// and each tier's half width as a fraction of the tree's half width.
private val PineTierTop = floatArrayOf(0f, 0.28f, 0.52f)
private val PineTierBottom = floatArrayOf(0.58f, 0.82f, 1f)
private val PineTierHalf = floatArrayOf(0.5f, 0.78f, 1f)
private const val FOREST_GROUND_TOP = 0.96f

// Craft sizes are fractions of the width, so proportions hold at any aspect ratio.
// Positions are fractions of width (x) and height (y).
private const val UFO_CX = 0.525f
private const val UFO_CY = 0.56f
private const val UFO_TILT_RAD = -0.105f
private const val UFO_RX = 0.0425f
private const val UFO_RY = 0.0095f
private const val UFO_DOME_RX = 0.0215f
private const val UFO_DOME_RY = 0.0150f
private const val UFO_DOME_CY = -0.0015f
private const val UFO_LIGHT_R = 0.0024f
private const val UFO_LIGHT_Y = 0.0028f
private const val BEAM_HALF_TOP = 0.02f
private const val BEAM_HALF_BOTTOM = 0.09f
private const val BEAM_BOTTOM = 0.76f
private val UfoLightX = floatArrayOf(-0.028f, -0.009f, 0.009f, 0.028f)

// Alien in the dome, relative to the saucer centre.
private const val ALIEN_CY = -0.008f
private const val ALIEN_R = 0.0062f
private const val ALIEN_EYE_X = 0.0028f
private const val ALIEN_EYE_R = 0.0016f
private const val ALIEN_STEPS = 12

// Cow in the beam: tilted, head up. Lengths are in units of COW_UNIT (fraction of width).
private const val COW_UNIT = 0.045f
private const val COW_CY = 0.66f
private const val COW_TILT_RAD = -0.30f

// Ariral "Warp Arrow" ship: length is a fraction of width; tilted up and to the right.
private const val SHIP_CX = 0.33f
private const val SHIP_CY = 0.58f
private const val SHIP_TILT_RAD = -0.384f
private const val SHIP_LENGTH = 0.095f
private val ShipThrusterY = floatArrayOf(-0.04f, 0f, 0.04f)

// Radio structures: positions are fractions of width (x) and height (y); sizes of width.
// Bottom of the mast and pedestals: just under the top edge of the ground strip (FOREST_GROUND_TOP).
private const val PLATFORM_BASE = 0.965f
private const val MAST_X = 0.10f
private const val MAST_TOP = 0.70f
private const val MAST_BASE_HALF = 0.012f
private const val MAST_TOP_HALF = 0.003f
// Six levels over the shorter mast keep the cell proportions of the earlier mast.
private const val MAST_LEVELS = 6
private const val MAST_LIGHT_R = 0.0035f
private const val LATTICE_HALF = 0.0007f
private const val PEDESTAL_TOP_HALF = 0.0035f
private const val PEDESTAL_BASE_HALF = 0.014f
private const val DISH_MINOR = 0.45f
private const val DISH_FEED = 0.7f
private const val DISH_HORN = 0.95f
private const val DISH_STEPS = 20
private const val DISH_A_X = 0.30f
private const val DISH_A_Y = 0.85f
private const val DISH_A_R = 0.026f
private const val DISH_A_AIM_RAD = -1.38f
private const val DISH_B_X = 0.54f
private const val DISH_B_Y = 0.85f
private const val DISH_B_R = 0.031f
private const val DISH_B_AIM_RAD = -1.66f

// Rozital pyramid, small and asleep, flying: fractions of width. Local coordinates, tilted
// by PYRAMID_TILT_RAD about its centre. Legs are hip and end points, folded under the base.
private const val PYRAMID_X = 0.185f
private const val PYRAMID_Y = 0.60f
private const val PYRAMID_TILT_RAD = -0.26f
private val PyramidFrontFace = floatArrayOf(-0.003f, -0.036f, -0.028f, 0.013f, 0.005f, 0.013f)
private val PyramidSideFace = floatArrayOf(-0.003f, -0.036f, 0.005f, 0.013f, 0.029f, 0.013f)
private val PyramidLegs = floatArrayOf(
    -0.021f, 0.010f, -0.026f, 0.026f,
    0.003f, 0.010f, 0.003f, 0.027f,
    0.021f, 0.010f, 0.026f, 0.025f,
)
private val PyramidPatchLightPts = floatArrayOf(
    -0.015f, -0.008f, -0.009f, -0.008f, -0.009f, -0.001f, -0.015f, -0.001f,
    0.003f, -0.015f, 0.007f, -0.015f, 0.007f, -0.010f, 0.003f, -0.010f,
)
private val PyramidPatchDarkPts = floatArrayOf(
    -0.008f, 0.003f, -0.001f, 0.003f, -0.001f, 0.008f, -0.008f, 0.008f,
    0.013f, 0.000f, 0.018f, 0.000f, 0.018f, 0.005f, 0.013f, 0.005f,
)
// Closed eye: a short curved line on the front face, two segments.
private val PyramidLidPts = floatArrayOf(
    -0.0125f, -0.0075f, -0.0085f, -0.0088f,
    -0.0085f, -0.0088f, -0.0045f, -0.0075f,
)
private val PyramidDotPts = floatArrayOf(0.0107f, -0.0513f, 0.0133f, -0.0513f, 0.0133f, -0.0487f, 0.0107f, -0.0487f)
private const val PYRAMID_LEG_HALF = 0.0035f
private const val PYRAMID_LID_HALF = 0.0006f
// Wisps as pairs of fractions (x, y).
private val Wisps = floatArrayOf(0.14f, 0.52f, 0.165f, 0.49f, 0.26f, 0.50f, 0.23f, 0.545f)
private const val WISP_R = 0.0014f

// Treehouse, on the right: fractions of width (x) and height (y); crown ry is in width units.
private val TREE_TRUNK = floatArrayOf(0.685f, 0.800f, 0.705f, 0.800f, 0.712f, 0.965f, 0.678f, 0.965f)
// Crown: centre x (fraction of width), top and base (fractions of height), half width (of width).
private const val TREE_CROWN_X = 0.695f
private const val TREE_CROWN_TOP = 0.65f
private const val TREE_CROWN_BASE = 0.80f
private const val TREE_CROWN_HALF = 0.0575f
private val CABIN_WALLS = floatArrayOf(0.667f, 0.810f, 0.723f, 0.810f, 0.723f, 0.860f, 0.667f, 0.860f)
private val CABIN_ROOF = floatArrayOf(0.663f, 0.810f, 0.727f, 0.810f, 0.695f, 0.770f)
private val CABIN_PLATFORM = floatArrayOf(0.655f, 0.860f, 0.735f, 0.860f, 0.735f, 0.870f, 0.655f, 0.870f)
private val CABIN_DOOR = floatArrayOf(0.680f, 0.830f, 0.692f, 0.830f, 0.692f, 0.860f, 0.680f, 0.860f)
private val CABIN_WINDOW = floatArrayOf(0.705f, 0.823f, 0.717f, 0.823f, 0.717f, 0.840f, 0.705f, 0.840f)
// Segments (x0, y0, x1, y1): plank seams, diagonal braces to the trunk, ladder rails and rungs.
private val CABIN_LINES = floatArrayOf(
    0.667f, 0.825f, 0.723f, 0.825f,
    0.667f, 0.845f, 0.723f, 0.845f,
    0.670f, 0.870f, 0.688f, 0.900f,
    0.720f, 0.870f, 0.702f, 0.900f,
    0.727f, 0.870f, 0.727f, 0.962f,
    0.733f, 0.870f, 0.733f, 0.962f,
    0.727f, 0.895f, 0.733f, 0.895f,
    0.727f, 0.920f, 0.733f, 0.920f,
    0.727f, 0.945f, 0.733f, 0.945f,
)
private const val CABIN_LINE_HALF = 0.0008f
// Campfire, beside the treehouse: logs as segments; flame base and unit in width fractions.
private val CAMP_LOGS = floatArrayOf(
    0.628f, 0.962f, 0.662f, 0.948f,
    0.628f, 0.948f, 0.662f, 0.962f,
    0.622f, 0.966f, 0.668f, 0.966f,
)
private const val CAMP_LOG_HALF = 0.0032f
// Ground light ellipses: centre x, centre y, rx, ry (width units).
private const val FIRE_X = 0.645f
private const val FIRE_BASE = 0.955f
private const val FIRE_UNIT = 0.025f
private const val FLAME_MID_SCALE = 0.7f
private const val FLAME_INNER_SCALE = 0.42f
// Flame outline in units of the flame height, base at y = 0 and tip at y = -1.
private val FLAME_SHAPE = floatArrayOf(
    -0.45f, 0f, -0.36f, -0.45f, -0.14f, -0.70f, 0.02f, -1.00f, 0.16f, -0.66f, 0.32f, -0.42f, 0.45f, 0f,
)
private const val UFO_STEPS = 24
private const val DOME_STEPS = 12
private const val LIGHT_STEPS = 8

// Satellites as quadruples: x (fraction of width), y (fraction of height),
// span (fraction of width), angle in degrees.
private val Satellites = floatArrayOf(
    0.72f, 0.09f, 0.022f, -20f,
    0.30f, 0.07f, 0.028f, 15f,
    0.40f, 0.05f, 0.034f, -35f,
)
private val DEG_TO_RAD: Float = (PI / 180.0).toFloat()
private val TWO_PI: Float = (2.0 * PI).toFloat()

// Alternating x, y fractions.
private val MountainsBack = floatArrayOf(
    0f, 0.62f, 0.12f, 0.50f, 0.22f, 0.60f, 0.38f, 0.38f, 0.50f, 0.56f,
    0.60f, 0.48f, 0.74f, 0.64f, 0.88f, 0.46f, 1f, 0.58f, 1f, 1f, 0f, 1f,
)
private val MountainsFront = floatArrayOf(
    0f, 0.80f, 0.16f, 0.68f, 0.30f, 0.82f, 0.48f, 0.70f, 0.58f, 0.78f,
    0.76f, 0.60f, 0.90f, 0.76f, 1f, 0.70f, 1f, 1f, 0f, 1f,
)
private val FacetsLight = arrayOf(
    floatArrayOf(0f, 0f, 0.34f, 0f, 0.20f, 0.42f),
    floatArrayOf(0.62f, 0f, 0.80f, 0.36f, 0.48f, 0.54f),
    floatArrayOf(0f, 0.66f, 0.20f, 0.42f, 0.30f, 1f),
)
private val FacetsSoft = arrayOf(
    floatArrayOf(0.34f, 0f, 0.48f, 0.54f, 0.20f, 0.42f),
    floatArrayOf(0.80f, 0.36f, 1f, 0.62f, 0.70f, 0.78f),
    floatArrayOf(0.48f, 0.54f, 0.70f, 0.78f, 0.30f, 1f),
)
private val FacetsDeep = arrayOf(
    floatArrayOf(1f, 0f, 1f, 0.62f, 0.80f, 0.36f),
    floatArrayOf(0.70f, 0.78f, 1f, 1f, 0.30f, 1f),
)

private fun layersFor(wallpaper: SuggestedWallpaper, size: Size): List<SceneLayer> =
    when (wallpaper) {
        SuggestedWallpaper.WAVES -> {
            val line = Stroke(
                width = (size.minDimension * LINE_WIDTH_FRACTION).coerceAtLeast(MIN_LINE_WIDTH_PX),
            )
            val lines = Path().apply {
                addCurve(WaveLineHigh, size)
                addCurve(WaveLineLow, size)
            }
            listOf(
                SceneLayer(hills(WaveBack, size), SoftLight),
                SceneLayer(hills(WaveFront, size), SoftShadow),
                SceneLayer(lines, LineLight, line),
            )
        }
        SuggestedWallpaper.MOUNTAINS -> listOf(
            SceneLayer(polygons(size, MountainsBack), SoftShadow),
            SceneLayer(polygons(size, MountainsFront), DeepShadow),
        )
        SuggestedWallpaper.DUNES -> listOf(
            SceneLayer(hills(DuneBack, size), SoftLight),
            SceneLayer(hills(DuneMiddle, size), SoftShadow),
            SceneLayer(hills(DuneFront, size), SoftShadow),
        )
        SuggestedWallpaper.NIGHT -> listOf(
            SceneLayer(stars(size), StarLight),
            SceneLayer(hills(NightHills, size), DeepShadow),
        )
        SuggestedWallpaper.FOREST -> forestLayers(size)
        SuggestedWallpaper.AURORA -> listOf(
            SceneLayer(ribbon(AuroraHighTop, AuroraHighBottom, size), AuroraBlue),
            SceneLayer(ribbon(AuroraLowTop, AuroraLowBottom, size), AuroraGreen),
            SceneLayer(hills(AuroraHills, size), DeepShadow),
        )
        SuggestedWallpaper.FACETS -> listOf(
            SceneLayer(polygons(size, *FacetsLight), SoftLight),
            SceneLayer(polygons(size, *FacetsSoft), SoftShadow),
            SceneLayer(polygons(size, *FacetsDeep), DeepShadow),
        )
    }

// endregion

// region Path builders

private fun Path.addCurve(heights: FloatArray, size: Size) {
    moveTo(0f, heights.first() * size.height)
    curveThrough(heights, size, reversed = false)
}

// Continues from the current point, which must already be the first point of the curve.
// Control points sit at mid-segment, so the curve is horizontal and smooth at every point.
private fun Path.curveThrough(heights: FloatArray, size: Size, reversed: Boolean) {
    val last = heights.lastIndex
    val step = size.width / last
    for (i in 1..last) {
        val from = if (reversed) last - i + 1 else i - 1
        val to = if (reversed) last - i else i
        val midX = (from + to) * step / 2f
        val toY = heights[to] * size.height
        cubicTo(midX, heights[from] * size.height, midX, toY, to * step, toY)
    }
}

private fun hills(heights: FloatArray, size: Size): Path = Path().apply {
    addCurve(heights, size)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

private fun ribbon(top: FloatArray, bottom: FloatArray, size: Size): Path = Path().apply {
    addCurve(top, size)
    lineTo(size.width, bottom.last() * size.height)
    curveThrough(bottom, size, reversed = true)
    close()
}

private fun polygons(size: Size, vararg shapes: FloatArray): Path = Path().apply {
    for (points in shapes) {
        moveTo(points[0] * size.width, points[1] * size.height)
        for (i in 2 until points.size step 2) {
            lineTo(points[i] * size.width, points[i + 1] * size.height)
        }
        close()
    }
}

// Draw order: stars, satellites, ship, beam, cow, hull, alien, dome, lights, pyramid, far pines,
// antennas, tree and treehouse, near pines, ground, campfire.
private fun forestLayers(size: Size): List<SceneLayer> {
    val w = size.width
    val ufo = Pose(UFO_CX * w, UFO_CY * size.height, UFO_TILT_RAD)
    val cow = Pose(UFO_CX * w, COW_CY * size.height, COW_TILT_RAD)
    val ship = Pose(SHIP_CX * w, SHIP_CY * size.height, SHIP_TILT_RAD)
    val pyramid = Pose(PYRAMID_X * w, PYRAMID_Y * size.height, PYRAMID_TILT_RAD)
    val dishA = Pose(DISH_A_X * w, DISH_A_Y * size.height, DISH_A_AIM_RAD)
    val dishB = Pose(DISH_B_X * w, DISH_B_Y * size.height, DISH_B_AIM_RAD)
    return listOf(
        SceneLayer(stars(size, FOREST_STAR_SEED), StarLight),
        SceneLayer(satellites(size), SatelliteColor),
        SceneLayer(shipPoly(w, ship, -0.5f, -0.07f, -0.5f, 0.07f, -0.8f, 0.02f, -0.8f, -0.02f), ShipGlowOuter),
        SceneLayer(shipPoly(w, ship, -0.5f, -0.04f, -0.5f, 0.04f, -0.66f, 0.01f, -0.66f, -0.01f), ShipGlowInner),
        SceneLayer(shipPoly(w, ship, 0.5f, 0f, -0.5f, -0.10f, -0.5f, 0.02f), ShipLight),
        SceneLayer(shipPoly(w, ship, 0.5f, 0f, -0.5f, 0.02f, -0.5f, 0.10f), ShipMid),
        SceneLayer(shipPoly(w, ship, -0.5f, -0.10f, -0.5f, 0.10f, -0.36f, 0f), ShipNotch),
        SceneLayer(shipThrusters(w, ship), ShipThruster),
        SceneLayer(beam(size, ufo), UfoBeam),
        SceneLayer(cowBody(w, cow), CowBody),
        SceneLayer(cowPatches(w, cow), CowPatch),
        SceneLayer(saucerBody(w, ufo), UfoHull),
        SceneLayer(alien(w, ufo), AlienColor),
        SceneLayer(alienEyes(w, ufo), AlienEye),
        SceneLayer(saucerDome(w, ufo), UfoDome),
        SceneLayer(saucerLights(w, ufo), UfoLight),
        SceneLayer(wisps(size), WispColor),
        SceneLayer(pyramidLegs(w, pyramid), PyramidLeg),
        SceneLayer(unitPoly(w, pyramid, PyramidFrontFace), PyramidFront),
        SceneLayer(unitPoly(w, pyramid, PyramidSideFace), PyramidSide),
        SceneLayer(unitPoly(w, pyramid, PyramidPatchLightPts), PyramidPatchLight),
        SceneLayer(unitPoly(w, pyramid, PyramidPatchDarkPts), PyramidPatchDark),
        SceneLayer(pyramidLid(w, pyramid), PyramidLid),
        SceneLayer(unitPoly(w, pyramid, PyramidDotPts), PyramidDot),
        SceneLayer(pines(size, ForestFar), FarPine),
        SceneLayer(mastLattice(size), RadioStrut),
        SceneLayer(mastLight(size), RadioLight),
        SceneLayer(dishPedestal(size, DISH_A_X, DISH_A_Y), RadioDish),
        SceneLayer(dishFace(size, dishA, DISH_A_R), RadioDish),
        SceneLayer(dishFrame(size, dishA, DISH_A_R), RadioStrut),
        SceneLayer(dishPedestal(size, DISH_B_X, DISH_B_Y), RadioDish),
        SceneLayer(dishFace(size, dishB, DISH_B_R), RadioDish),
        SceneLayer(dishFrame(size, dishB, DISH_B_R), RadioStrut),
        SceneLayer(fracPoly(size, *TREE_TRUNK), TreeTrunkColor),
        SceneLayer(treeCrown(size), NearPine),
        SceneLayer(fracPoly(size, *CABIN_WALLS), CabinWallColor),
        SceneLayer(fracPoly(size, *CABIN_ROOF), CabinRoofColor),
        SceneLayer(fracPoly(size, *CABIN_PLATFORM), CabinWallColor),
        SceneLayer(cabinLines(size), CabinDarkColor),
        SceneLayer(fracPoly(size, *CABIN_DOOR), CabinDarkColor),
        SceneLayer(fracPoly(size, *CABIN_WINDOW), CabinWindowColor),
        SceneLayer(pines(size, ForestNear), NearPine),
        SceneLayer(ground(size, FOREST_GROUND_TOP), NearPine),
        SceneLayer(campLogs(size), TreeTrunkColor),
        SceneLayer(flame(size, 1f), FlameOuter),
        SceneLayer(flame(size, FLAME_MID_SCALE), FlameMid),
        SceneLayer(flame(size, FLAME_INNER_SCALE), FlameInner),
    )
}

// Rotates local craft coordinates around a centre.
private class Pose(val cx: Float, val cy: Float, angle: Float) {
    private val cosA = cos(angle)
    private val sinA = sin(angle)

    fun at(lx: Float, ly: Float): Offset =
        Offset(cx + lx * cosA - ly * sinA, cy + lx * sinA + ly * cosA)
}

private fun Path.addPoseEllipse(
    pose: Pose,
    centreX: Float,
    centreY: Float,
    rx: Float,
    ry: Float,
    startRad: Float,
    sweepRad: Float,
    steps: Int,
) {
    for (k in 0..steps) {
        val t = startRad + sweepRad * k / steps
        val p = pose.at(centreX + rx * cos(t), centreY + ry * sin(t))
        if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}

private fun Path.addPoseRect(pose: Pose, x0: Float, y0: Float, x1: Float, y1: Float) {
    // Same vertex order for every rectangle, so overlapping ones union under NonZero fill.
    val a = pose.at(x0, y0)
    val b = pose.at(x1, y0)
    val c = pose.at(x1, y1)
    val d = pose.at(x0, y1)
    moveTo(a.x, a.y)
    lineTo(b.x, b.y)
    lineTo(c.x, c.y)
    lineTo(d.x, d.y)
    close()
}

private fun satellites(size: Size): Path = Path().apply {
    for (i in Satellites.indices step 4) {
        val pose = Pose(
            Satellites[i] * size.width,
            Satellites[i + 1] * size.height,
            Satellites[i + 3] * DEG_TO_RAD,
        )
        val s = Satellites[i + 2] * size.width
        val body = 0.15f * s
        addPoseRect(pose, -body, -body, body, body)
        addPoseRect(pose, 0.15f * s, -0.08f * s, 0.5f * s, 0.08f * s)
        addPoseRect(pose, -0.5f * s, -0.08f * s, -0.15f * s, 0.08f * s)
        addPoseRect(pose, -0.012f * s, -body - 0.2f * s, 0.012f * s, -body)
    }
}

// Ship coordinates are in units of the ship length; the tip points along +x.
private fun Path.addPosePolygon(pose: Pose, unit: Float, vararg points: Float) {
    for (i in points.indices step 2) {
        val p = pose.at(points[i] * unit, points[i + 1] * unit)
        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}

private fun shipPoly(width: Float, ship: Pose, vararg points: Float): Path = Path().apply {
    addPosePolygon(ship, SHIP_LENGTH * width, *points)
}

private fun shipThrusters(width: Float, ship: Pose): Path = Path().apply {
    val unit = SHIP_LENGTH * width
    for (y in ShipThrusterY) {
        addPoseEllipse(ship, -0.47f * unit, y * unit, 0.02f * unit, 0.02f * unit, 0f, TWO_PI, LIGHT_STEPS)
    }
}

// Folded legs: chunky, blunt bundles under the base, in the pyramid's local frame.
private fun pyramidLegs(width: Float, pyramid: Pose): Path = Path().apply {
    for (i in PyramidLegs.indices step 4) {
        val hip = pyramid.at(PyramidLegs[i] * width, PyramidLegs[i + 1] * width)
        val end = pyramid.at(PyramidLegs[i + 2] * width, PyramidLegs[i + 3] * width)
        addSegment(hip.x, hip.y, end.x, end.y, PYRAMID_LEG_HALF * width)
    }
}

private fun pyramidLid(width: Float, pyramid: Pose): Path = Path().apply {
    for (i in PyramidLidPts.indices step 4) {
        val a = pyramid.at(PyramidLidPts[i] * width, PyramidLidPts[i + 1] * width)
        val b = pyramid.at(PyramidLidPts[i + 2] * width, PyramidLidPts[i + 3] * width)
        addSegment(a.x, a.y, b.x, b.y, PYRAMID_LID_HALF * width)
    }
}

private fun unitPoly(width: Float, pose: Pose, points: FloatArray): Path = Path().apply {
    addPosePolygon(pose, width, *points)
}

private fun cabinLines(size: Size): Path = Path().apply {
    for (i in CABIN_LINES.indices step 4) {
        addSegment(
            CABIN_LINES[i] * size.width, CABIN_LINES[i + 1] * size.height,
            CABIN_LINES[i + 2] * size.width, CABIN_LINES[i + 3] * size.height,
            CABIN_LINE_HALF * size.width,
        )
    }
}

private fun campLogs(size: Size): Path = Path().apply {
    for (i in CAMP_LOGS.indices step 4) {
        addSegment(
            CAMP_LOGS[i] * size.width, CAMP_LOGS[i + 1] * size.height,
            CAMP_LOGS[i + 2] * size.width, CAMP_LOGS[i + 3] * size.height,
            CAMP_LOG_HALF * size.width,
        )
    }
}

// One flame layer: the outline scaled by 'scale', standing on the same base line.
private fun flame(size: Size, scale: Float): Path = Path().apply {
    val unit = FIRE_UNIT * size.width * scale
    val cx = FIRE_X * size.width
    val baseY = FIRE_BASE * size.height
    for (i in FLAME_SHAPE.indices step 2) {
        val x = cx + FLAME_SHAPE[i] * unit
        val y = baseY + FLAME_SHAPE[i + 1] * unit
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

// Polygon from pairs of fractions (x, y).
private fun fracPoly(size: Size, vararg points: Float): Path = Path().apply {
    for (i in points.indices step 2) {
        val x = points[i] * size.width
        val y = points[i + 1] * size.height
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun wisps(size: Size): Path = Path().apply {
    val r = WISP_R * size.width
    for (i in Wisps.indices step 2) {
        val centre = Pose(Wisps[i] * size.width, Wisps[i + 1] * size.height, 0f)
        addPoseEllipse(centre, 0f, 0f, r, r, 0f, TWO_PI, LIGHT_STEPS)
    }
}

// Segment as a flat quad. The sign of n is fixed, so every quad has the same winding and
// crossing segments union under NonZero fill.
private fun Path.addSegment(ax: Float, ay: Float, bx: Float, by: Float, halfT: Float) {
    val dx = bx - ax
    val dy = by - ay
    val k = halfT / sqrt(dx * dx + dy * dy)
    val nx = -dy * k
    val ny = dx * k
    moveTo(ax + nx, ay + ny)
    lineTo(bx + nx, by + ny)
    lineTo(bx - nx, by - ny)
    lineTo(ax - nx, ay - ny)
    close()
}

private fun mastLattice(size: Size): Path = Path().apply {
    val w = size.width
    val cx = MAST_X * w
    val baseY = PLATFORM_BASE * size.height
    val topY = MAST_TOP * size.height
    val half = LATTICE_HALF * w
    fun levelY(k: Int): Float = baseY + (topY - baseY) * k / MAST_LEVELS
    fun levelHalf(k: Int): Float =
        (MAST_BASE_HALF + (MAST_TOP_HALF - MAST_BASE_HALF) * k / MAST_LEVELS) * w
    for (k in 0..MAST_LEVELS) {
        addSegment(cx - levelHalf(k), levelY(k), cx + levelHalf(k), levelY(k), half)
    }
    for (k in 0 until MAST_LEVELS) {
        if (k % 2 == 0) {
            addSegment(cx - levelHalf(k), levelY(k), cx + levelHalf(k + 1), levelY(k + 1), half)
        } else {
            addSegment(cx + levelHalf(k), levelY(k), cx - levelHalf(k + 1), levelY(k + 1), half)
        }
    }
    addSegment(cx - levelHalf(0), baseY, cx - levelHalf(MAST_LEVELS), topY, half)
    addSegment(cx + levelHalf(0), baseY, cx + levelHalf(MAST_LEVELS), topY, half)
    // Two small side antennas.
    addSegment(cx, levelY(3), cx + 0.016f * w, levelY(3) - 0.012f * size.height, half)
    addSegment(cx, levelY(5), cx - 0.014f * w, levelY(5) - 0.010f * size.height, half)
}

private fun mastLight(size: Size): Path = Path().apply {
    val light = Pose(MAST_X * size.width, MAST_TOP * size.height, 0f)
    val r = MAST_LIGHT_R * size.width
    addPoseEllipse(light, 0f, 0f, r, r, 0f, TWO_PI, LIGHT_STEPS)
}

private fun dishPedestal(size: Size, x: Float, y: Float): Path = Path().apply {
    val w = size.width
    val top = PEDESTAL_TOP_HALF * w
    val base = PEDESTAL_BASE_HALF * w
    val px = x * w
    val baseY = PLATFORM_BASE * size.height
    moveTo(px - top, y * size.height)
    lineTo(px + top, y * size.height)
    lineTo(px + base, baseY)
    lineTo(px - base, baseY)
    close()
}

// Dish seen three-quarter: a flat ellipse, narrow along the aim direction (local x).
private fun dishFace(size: Size, dish: Pose, radius: Float): Path = Path().apply {
    val r = radius * size.width
    addPoseEllipse(dish, 0f, 0f, DISH_MINOR * r, r, 0f, TWO_PI, DISH_STEPS)
}

// Two struts from the rim to the feed, and the feed horn in front of the dish.
private fun dishFrame(size: Size, dish: Pose, radius: Float): Path = Path().apply {
    val r = radius * size.width
    val half = LATTICE_HALF * size.width
    val rimTop = dish.at(0f, r)
    val rimBottom = dish.at(0f, -r)
    val feed = dish.at(DISH_FEED * r, 0f)
    val horn = dish.at(DISH_HORN * r, 0f)
    addSegment(rimTop.x, rimTop.y, feed.x, feed.y, half)
    addSegment(rimBottom.x, rimBottom.y, feed.x, feed.y, half)
    addSegment(feed.x, feed.y, horn.x, horn.y, half * 2f)
}

private fun saucerBody(width: Float, ufo: Pose): Path = Path().apply {
    addPoseEllipse(ufo, 0f, 0f, UFO_RX * width, UFO_RY * width, 0f, TWO_PI, UFO_STEPS)
}

private fun saucerDome(width: Float, ufo: Pose): Path = Path().apply {
    addPoseEllipse(
        ufo, 0f, UFO_DOME_CY * width, UFO_DOME_RX * width, UFO_DOME_RY * width,
        PI.toFloat(), PI.toFloat(), DOME_STEPS,
    )
}

private fun saucerLights(width: Float, ufo: Pose): Path = Path().apply {
    for (x in UfoLightX) {
        addPoseEllipse(
            ufo, x * width, UFO_LIGHT_Y * width, UFO_LIGHT_R * width, UFO_LIGHT_R * width,
            0f, TWO_PI, LIGHT_STEPS,
        )
    }
}

private fun beam(size: Size, ufo: Pose): Path = Path().apply {
    val top = ufo.at(-BEAM_HALF_TOP * size.width, UFO_RY * size.width)
    val topRight = ufo.at(BEAM_HALF_TOP * size.width, UFO_RY * size.width)
    val bottom = BEAM_BOTTOM * size.height
    val bottomRight = ufo.cx + BEAM_HALF_BOTTOM * size.width
    val bottomLeft = ufo.cx - BEAM_HALF_BOTTOM * size.width
    moveTo(top.x, top.y)
    lineTo(topRight.x, topRight.y)
    lineTo(bottomRight, bottom)
    lineTo(bottomLeft, bottom)
    close()
}

// Side view, facing right. Rectangles only, so they share one winding and union under NonZero.
private fun cowBody(width: Float, cow: Pose): Path = Path().apply {
    val u = COW_UNIT * width
    fun rect(x0: Float, y0: Float, x1: Float, y1: Float) =
        addPoseRect(cow, x0 * u, y0 * u, x1 * u, y1 * u)
    rect(-0.32f, -0.16f, 0.22f, 0.10f) // body
    rect(0.18f, -0.26f, 0.36f, -0.02f) // head
    rect(0.34f, -0.12f, 0.44f, -0.02f) // snout
    rect(0.22f, -0.34f, 0.25f, -0.26f) // horn
    rect(0.30f, -0.34f, 0.33f, -0.26f) // horn
    rect(-0.42f, -0.13f, -0.32f, -0.09f) // tail
    rect(-0.28f, 0.10f, -0.20f, 0.30f) // leg
    rect(-0.14f, 0.10f, -0.06f, 0.30f) // leg
    rect(0.04f, 0.10f, 0.12f, 0.30f) // leg
    rect(0.16f, 0.10f, 0.24f, 0.30f) // leg
}

private fun cowPatches(width: Float, cow: Pose): Path = Path().apply {
    val u = COW_UNIT * width
    fun rect(x0: Float, y0: Float, x1: Float, y1: Float) =
        addPoseRect(cow, x0 * u, y0 * u, x1 * u, y1 * u)
    rect(-0.22f, -0.13f, -0.08f, -0.03f)
    rect(0.00f, -0.15f, 0.12f, -0.07f)
    rect(-0.04f, 0.00f, 0.06f, 0.07f)
}

private fun alien(width: Float, ufo: Pose): Path = Path().apply {
    addPoseEllipse(ufo, 0f, ALIEN_CY * width, ALIEN_R * width, ALIEN_R * width, 0f, TWO_PI, ALIEN_STEPS)
}

private fun alienEyes(width: Float, ufo: Pose): Path = Path().apply {
    for (side in floatArrayOf(-1f, 1f)) {
        addPoseEllipse(
            ufo, side * ALIEN_EYE_X * width, ALIEN_CY * width,
            ALIEN_EYE_R * width, ALIEN_EYE_R * width, 0f, TWO_PI, LIGHT_STEPS,
        )
    }
}

private fun pines(size: Size, trees: FloatArray): Path = Path().apply {
    for (i in trees.indices step 3) {
        val cx = trees[i] * size.width
        val treeHeight = trees[i + 1] * size.height
        // Trees keep their look in portrait: width follows the shorter side (equal to the height in landscape).
        val halfWidth = trees[i + 2] * size.minDimension / 2f
        addPineTiers(cx, size.height - treeHeight, treeHeight, halfWidth)
    }
}

// Stepped conifer from its apex down to its base. Every triangle keeps the same winding,
// so overlaps union under NonZero fill.
private fun Path.addPineTiers(cx: Float, apex: Float, treeHeight: Float, halfWidth: Float) {
    for (tier in PineTierTop.indices) {
        val tierTop = apex + treeHeight * PineTierTop[tier]
        val tierBottom = apex + treeHeight * PineTierBottom[tier]
        val half = halfWidth * PineTierHalf[tier]
        moveTo(cx, tierTop)
        lineTo(cx + half, tierBottom)
        lineTo(cx - half, tierBottom)
        close()
    }
}

// Treehouse crown: the same conifer foliage as the near pines, bigger.
private fun treeCrown(size: Size): Path = Path().apply {
    addPineTiers(
        TREE_CROWN_X * size.width,
        TREE_CROWN_TOP * size.height,
        (TREE_CROWN_BASE - TREE_CROWN_TOP) * size.height,
        TREE_CROWN_HALF * size.width,
    )
}

private fun ground(size: Size, top: Float): Path = Path().apply {
    addRect(Rect(Offset(0f, size.height * top), Size(size.width, size.height * (1f - top))))
}

private fun stars(size: Size, seed: Int = STAR_SEED): Path = Path().apply {
    val random = Random(seed)
    repeat(STAR_COUNT) {
        val x = random.nextFloat() * size.width
        val y = random.nextFloat() * size.height * STAR_AREA_HEIGHT
        val fraction = STAR_MIN_FRACTION +
            random.nextFloat() * (STAR_MAX_FRACTION - STAR_MIN_FRACTION)
        val side = (fraction * size.minDimension).coerceAtLeast(STAR_MIN_PX)
        addRect(Rect(Offset(x, y), Size(side, side)))
    }
}

// endregion
