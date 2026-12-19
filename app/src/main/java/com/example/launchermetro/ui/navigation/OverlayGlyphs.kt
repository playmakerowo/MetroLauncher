package com.example.launchermetro.ui.navigation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import com.example.launchermetro.ui.theme.AccentRed
import kotlin.math.cos
import kotlin.math.sin

// Small line glyphs drawn with Canvas, so the overlays need no icon dependency.

/** A box with an arrow leaving its top-right corner: "Abrir". */
@Composable
internal fun OpenGlyph() {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx()
        drawRect(
            color = OVERLAY_TEXT_COLOR,
            topLeft = Offset(0f, s * 0.25f),
            size = Size(s * 0.6f, s * 0.6f),
            style = Stroke(width = stroke),
        )
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.4f, s * 0.6f), Offset(s, 0f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.55f, 0f), Offset(s, 0f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s, 0f), Offset(s, s * 0.45f), stroke, StrokeCap.Square)
    }
}

/** Two opposing arrows: "Mover". */
@Composable
internal fun MoveGlyph() {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx()
        val mid = s / 2f
        drawLine(OVERLAY_TEXT_COLOR, Offset(0f, mid), Offset(s, mid), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(0f, mid), Offset(s * 0.3f, mid - s * 0.25f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(0f, mid), Offset(s * 0.3f, mid + s * 0.25f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s, mid), Offset(s * 0.7f, mid - s * 0.25f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s, mid), Offset(s * 0.7f, mid + s * 0.25f), stroke, StrokeCap.Square)
    }
}

/**
 * An outlined rectangle with the given width:height [aspect], centered in the icon slot, which keeps
 * the same width for every shape: [SIZE_GLYPH_SQUARE], [SIZE_GLYPH_WIDE] (2:1) or [SIZE_GLYPH_WIDEST] (3:1).
 * It shows the shape the tile will have after "Aumentar tamaño" / "Reducir tamaño".
 */
@Composable
internal fun SizeGlyph(aspect: Float) {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val width = if (aspect <= SIZE_GLYPH_SQUARE) s * SIZE_GLYPH_SQUARE_SIDE else s
        val height = if (aspect <= SIZE_GLYPH_SQUARE) width else width / aspect
        drawRect(
            color = OVERLAY_TEXT_COLOR,
            topLeft = Offset((s - width) / 2f, (s - height) / 2f),
            size = Size(width, height),
            style = Stroke(width = OVERLAY_ICON_STROKE.toPx()),
        )
    }
}

/** A check mark: the chosen language. */
@Composable
internal fun CheckGlyph() {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx() * 1.5f
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.1f, s * 0.55f), Offset(s * 0.4f, s * 0.85f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.4f, s * 0.85f), Offset(s * 0.92f, s * 0.2f), stroke, StrokeCap.Square)
    }
}

/** A horizontal bar: remove a block ("Bloques", "En el inicio"). */
@Composable
internal fun MinusGlyph() {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.1f, s / 2f), Offset(s * 0.9f, s / 2f), OVERLAY_ICON_STROKE.toPx() * 1.5f, StrokeCap.Square)
    }
}

/** A cross of two bars: add a block ("Bloques", "Agregar"). */
@Composable
internal fun PlusGlyph() {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx() * 1.5f
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.1f, s / 2f), Offset(s * 0.9f, s / 2f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s / 2f, s * 0.1f), Offset(s / 2f, s * 0.9f), stroke, StrokeCap.Square)
    }
}

/** A bin: "Desinstalar" and "Eliminar carpeta". */
@Composable
internal fun UninstallGlyph() {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx()
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.1f, s * 0.2f), Offset(s * 0.9f, s * 0.2f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.38f, s * 0.05f), Offset(s * 0.62f, s * 0.05f), stroke, StrokeCap.Square)
        drawRect(
            color = OVERLAY_TEXT_COLOR,
            topLeft = Offset(s * 0.22f, s * 0.3f),
            size = Size(s * 0.56f, s * 0.65f),
            style = Stroke(width = stroke),
        )
    }
}

/** Four small squares in a 2x2 grid: "Sección". */
@Composable
internal fun SectionGlyph() {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val cell = s * 0.4f
        val stroke = OVERLAY_ICON_STROKE.toPx()
        for (row in 0 until 2) {
            for (column in 0 until 2) {
                drawRect(
                    color = OVERLAY_TEXT_COLOR,
                    topLeft = Offset(column * s * 0.6f, row * s * 0.6f),
                    size = Size(cell, cell),
                    style = Stroke(width = stroke),
                )
            }
        }
    }
}

/** A folder outline with its tab: "Carpeta…". */
@Composable
internal fun FolderGlyph() {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx()
        drawRect(
            color = OVERLAY_TEXT_COLOR,
            topLeft = Offset(s * 0.05f, s * 0.3f),
            size = Size(s * 0.9f, s * 0.55f),
            style = Stroke(width = stroke),
        )
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.05f, s * 0.3f), Offset(s * 0.05f, s * 0.15f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.05f, s * 0.15f), Offset(s * 0.4f, s * 0.15f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.4f, s * 0.15f), Offset(s * 0.52f, s * 0.3f), stroke, StrokeCap.Square)
    }
}

/** A pen over a line: "Cambiar nombre". */
@Composable
internal fun RenameGlyph() {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx()
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.25f, s * 0.65f), Offset(s * 0.8f, s * 0.1f), stroke * 2f, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.1f, s * 0.9f), Offset(s * 0.9f, s * 0.9f), stroke, StrokeCap.Square)
    }
}

/** A cross: "Quitar del inicio" and "Quitar de la carpeta". */
@Composable
internal fun RemoveGlyph() {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx()
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.2f, s * 0.2f), Offset(s * 0.8f, s * 0.8f), stroke, StrokeCap.Square)
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.8f, s * 0.2f), Offset(s * 0.2f, s * 0.8f), stroke, StrokeCap.Square)
    }
}

/** A flat head-and-shoulders silhouette: the device settings entry. */
@Composable
internal fun UserGlyph(glyphSize: Dp = OVERLAY_ICON_SIZE) {
    Canvas(modifier = Modifier.size(glyphSize)) {
        val s = size.minDimension
        drawCircle(color = OVERLAY_TEXT_COLOR, radius = s * 0.21f, center = Offset(s / 2f, s * 0.27f))
        // Shoulders: the top half of an ellipse, cut flat at the bottom.
        drawArc(
            color = OVERLAY_TEXT_COLOR,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(s * 0.12f, s * 0.55f),
            size = Size(s * 0.76f, s * 0.78f),
        )
    }
}

/** Bell for the setup icon in the top bar, with a red "i" badge. Composed only while setup is pending. */
@Composable
internal fun BellGlyph(glyphSize: Dp = OVERLAY_ICON_SIZE) {
    Canvas(modifier = Modifier.size(SETTINGS_TOUCH_SIZE)) {
        val s = glyphSize.toPx()
        val ox = (size.width - s) / 2f
        val oy = (size.height - s) / 2f
        val stroke = OVERLAY_ICON_STROKE.toPx() * 1.5f
        fun x(p: Float) = ox + s * p
        fun y(p: Float) = oy + s * p
        val dome = Path().apply {
            moveTo(x(0.25f), y(0.72f))
            lineTo(x(0.25f), y(0.46f))
            arcTo(Rect(Offset(x(0.25f), y(0.22f)), Size(s * 0.5f, s * 0.48f)), 180f, 180f, false)
            lineTo(x(0.75f), y(0.72f))
            close()
        }
        drawPath(dome, OVERLAY_TEXT_COLOR, style = Stroke(width = stroke))
        drawLine(OVERLAY_TEXT_COLOR, Offset(x(0.18f), y(0.72f)), Offset(x(0.82f), y(0.72f)), stroke, StrokeCap.Square)
        drawArc(OVERLAY_TEXT_COLOR, 0f, 180f, false, Offset(x(0.42f), y(0.72f)), Size(s * 0.16f, s * 0.16f), style = Stroke(width = stroke))
        drawLine(OVERLAY_TEXT_COLOR, Offset(x(0.5f), y(0.16f)), Offset(x(0.5f), y(0.24f)), stroke, StrokeCap.Square)
        val r = SETUP_BADGE_RADIUS.toPx()
        val margin = SETUP_BADGE_MARGIN.toPx()
        val c = Offset(size.width - r - margin, r + margin)
        drawCircle(color = AccentRed, radius = r, center = c)
        // Dot and stem: white on red, still legible over the bell outline.
        drawCircle(color = OVERLAY_TEXT_COLOR, radius = SETUP_BADGE_DOT_RADIUS.toPx(), center = Offset(c.x, c.y - r * 0.38f))
        drawLine(
            OVERLAY_TEXT_COLOR,
            Offset(c.x, c.y - r * 0.08f),
            Offset(c.x, c.y + r * 0.48f),
            SETUP_BADGE_STEM_WIDTH.toPx(),
            StrokeCap.Square,
        )
    }
}

/** Shield with a small green mark while the VPN is active; dimmed and unmarked when it is only reconnectable. */
@Composable
internal fun VpnGlyph(glyphSize: Dp = OVERLAY_ICON_SIZE, active: Boolean = true) {
    Canvas(modifier = Modifier.size(glyphSize)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx() * 1.5f
        val color = if (active) OVERLAY_TEXT_COLOR else OVERLAY_TEXT_COLOR.copy(alpha = VPN_OFF_GLYPH_ALPHA)
        val shield = Path().apply {
            moveTo(s * 0.5f, s * 0.12f)
            lineTo(s * 0.82f, s * 0.26f)
            lineTo(s * 0.82f, s * 0.52f)
            quadraticBezierTo(s * 0.8f, s * 0.76f, s * 0.5f, s * 0.9f)
            quadraticBezierTo(s * 0.2f, s * 0.76f, s * 0.18f, s * 0.52f)
            lineTo(s * 0.18f, s * 0.26f)
            close()
        }
        drawPath(shield, color, style = Stroke(width = stroke))
        // small key hole
        drawCircle(color, radius = s * 0.08f, center = Offset(s * 0.5f, s * 0.46f), style = Stroke(width = stroke))
        drawLine(color, Offset(s * 0.5f, s * 0.54f), Offset(s * 0.5f, s * 0.68f), stroke, StrokeCap.Square)
        if (active) {
            drawCircle(color = com.example.launchermetro.ui.theme.AccentGreen, radius = s * 0.11f, center = Offset(s * 0.78f, s * 0.76f))
        }
    }
}

/**
 * Connection icon of the top bar: Wi-Fi arcs, or a wired plug when [wired]. With no [internet] a diagonal slash
 * crosses it out. Same size and color as the other bar glyphs.
 */
@Composable
internal fun NetworkGlyph(glyphSize: Dp = OVERLAY_ICON_SIZE, wired: Boolean, internet: Boolean) {
    Canvas(modifier = Modifier.size(glyphSize)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx() * 1.5f
        if (wired) {
            drawRect(
                color = OVERLAY_TEXT_COLOR,
                topLeft = Offset(s * 0.25f, s * 0.2f),
                size = Size(s * 0.5f, s * 0.42f),
                style = Stroke(width = stroke),
            )
            for (i in 0 until 3) {
                val x = s * (0.375f + i * 0.125f)
                drawLine(OVERLAY_TEXT_COLOR, Offset(x, s * 0.2f), Offset(x, s * 0.34f), stroke, StrokeCap.Square)
            }
            drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.5f, s * 0.62f), Offset(s * 0.5f, s * 0.82f), stroke, StrokeCap.Square)
            drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.2f, s * 0.82f), Offset(s * 0.8f, s * 0.82f), stroke, StrokeCap.Square)
        } else {
            val center = Offset(s * 0.5f, s * 0.8f)
            for (radius in listOf(0.6f, 0.4f, 0.2f)) {
                val r = s * radius
                drawArc(
                    color = OVERLAY_TEXT_COLOR,
                    startAngle = 225f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = stroke),
                )
            }
            drawCircle(color = OVERLAY_TEXT_COLOR, radius = stroke * 0.7f, center = center)
        }
        if (!internet) {
            drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.12f, s * 0.1f), Offset(s * 0.88f, s * 0.9f), stroke * 1.2f, StrokeCap.Square)
        }
    }
}

/**
 * Reorder icon of the top bar: three square tiles and a pencil in the place of the fourth, with a clear gap between
 * the pencil and the tiles so it reads at TV size.
 */
@Composable
internal fun ReorderGlyph(glyphSize: Dp = OVERLAY_ICON_SIZE) {
    Canvas(modifier = Modifier.size(glyphSize)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx() * 1.5f
        val tile = s * 0.26f
        for ((column, row) in listOf(0 to 0, 1 to 0, 0 to 1)) {
            drawRect(
                color = OVERLAY_TEXT_COLOR,
                topLeft = Offset(s * (0.06f + column * 0.34f), s * (0.06f + row * 0.34f)),
                size = Size(tile, tile),
                style = Stroke(width = stroke),
            )
        }
        // Pencil along the up-right diagonal: nib at the bottom-left, a rotated body behind it.
        val nib = Offset(s * 0.5f, s * 0.92f)
        val half = s * 0.07f
        val along = Offset(0.7071f, -0.7071f)
        val across = Offset(0.7071f * half, 0.7071f * half)
        val bodyStart = nib + along * (s * 0.12f)
        val bodyEnd = nib + along * (s * 0.52f)
        val body = Path().apply {
            moveTo(bodyStart.x + across.x, bodyStart.y + across.y)
            lineTo(bodyEnd.x + across.x, bodyEnd.y + across.y)
            lineTo(bodyEnd.x - across.x, bodyEnd.y - across.y)
            lineTo(bodyStart.x - across.x, bodyStart.y - across.y)
            close()
        }
        drawPath(body, OVERLAY_TEXT_COLOR)
        val point = Path().apply {
            moveTo(bodyStart.x + across.x, bodyStart.y + across.y)
            lineTo(nib.x, nib.y)
            lineTo(bodyStart.x - across.x, bodyStart.y - across.y)
            close()
        }
        drawPath(point, OVERLAY_TEXT_COLOR)
    }
}

/** Flat square Metro switch: accent track and right knob when on, gray track and left knob when off. */
@Composable
internal fun VpnSwitchGlyph(on: Boolean) {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val w = size.width
        val h = size.height
        drawRect(
            color = if (on) com.example.launchermetro.ui.theme.AccentGreen else OVERLAY_SWITCH_OFF_COLOR,
            topLeft = Offset(0f, h * 0.25f),
            size = Size(w, h * 0.5f),
        )
        drawRect(
            color = OVERLAY_TEXT_COLOR,
            topLeft = Offset(if (on) w * 0.55f else w * 0.05f, h * 0.15f),
            size = Size(w * 0.4f, h * 0.7f),
        )
    }
}

/** Status mark for the setup panel: a check when done, a "!" when something is missing. */
@Composable
internal fun SetupStatusGlyph(done: Boolean, color: androidx.compose.ui.graphics.Color) {
    Canvas(modifier = Modifier.size(OVERLAY_ICON_SIZE)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx() * 1.5f
        drawCircle(color = color, radius = s * 0.45f, center = Offset(s / 2f, s / 2f), style = Stroke(width = stroke))
        if (done) {
            drawLine(color, Offset(s * 0.28f, s * 0.52f), Offset(s * 0.44f, s * 0.68f), stroke, StrokeCap.Square)
            drawLine(color, Offset(s * 0.44f, s * 0.68f), Offset(s * 0.72f, s * 0.34f), stroke, StrokeCap.Square)
        } else {
            drawLine(color, Offset(s / 2f, s * 0.28f), Offset(s / 2f, s * 0.58f), stroke, StrokeCap.Square)
            drawCircle(color = color, radius = stroke * 0.45f, center = Offset(s / 2f, s * 0.72f))
        }
    }
}

/** A magnifier: the app search. */
@Composable
internal fun SearchGlyph(glyphSize: Dp = OVERLAY_ICON_SIZE) {
    Canvas(modifier = Modifier.size(glyphSize)) {
        val s = size.minDimension
        val stroke = OVERLAY_ICON_STROKE.toPx() * 1.5f
        drawCircle(
            color = OVERLAY_TEXT_COLOR,
            radius = s * 0.28f,
            center = Offset(s * 0.42f, s * 0.42f),
            style = Stroke(width = stroke),
        )
        // The handle starts on the ring, at 45 degrees.
        drawLine(OVERLAY_TEXT_COLOR, Offset(s * 0.62f, s * 0.62f), Offset(s * 0.86f, s * 0.86f), stroke, StrokeCap.Square)
    }
}

/** A ring with eight teeth: the settings entry. */
@Composable
internal fun GearGlyph(glyphSize: Dp = OVERLAY_ICON_SIZE) {
    Canvas(modifier = Modifier.size(glyphSize)) {
        val s = size.minDimension
        val center = Offset(s / 2f, s / 2f)
        val stroke = OVERLAY_ICON_STROKE.toPx()
        drawCircle(
            color = OVERLAY_TEXT_COLOR,
            radius = s * 0.28f,
            center = center,
            style = Stroke(width = stroke * 1.5f),
        )
        for (i in 0 until 8) {
            val angle = Math.toRadians(i * 45.0)
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            drawLine(
                OVERLAY_TEXT_COLOR,
                Offset(center.x + dx * s * 0.32f, center.y + dy * s * 0.32f),
                Offset(center.x + dx * s * 0.48f, center.y + dy * s * 0.48f),
                stroke * 2.5f,
                StrokeCap.Square,
            )
        }
    }
}
