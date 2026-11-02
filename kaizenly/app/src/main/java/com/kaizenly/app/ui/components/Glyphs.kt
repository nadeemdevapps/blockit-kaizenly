package com.kaizenly.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun TimerGlyph(
    modifier: Modifier = Modifier,
    color: Color,
    accent: Color = color,
    rotation: Float = 0f,
) {
    Canvas(modifier = modifier.graphicsLayer { rotationZ = rotation }) {
        val s = size.minDimension
        val stroke = s * 0.09f
        val r = s * 0.36f
        val c = Offset(size.width / 2f, size.height * 0.56f)
        drawCircle(color, radius = r, center = c, style = Stroke(stroke))
        drawCircle(accent, radius = s * 0.055f, center = c)
        drawLine(
            color, Offset(c.x, c.y - s * 0.01f), Offset(c.x + s * 0.02f, c.y - r * 0.72f),
            strokeWidth = stroke * 0.8f, cap = StrokeCap.Round
        )
        drawLine(
            color, Offset(c.x, c.y - s * 0.01f), Offset(c.x - r * 0.6f, c.y + r * 0.28f),
            strokeWidth = stroke * 0.8f, cap = StrokeCap.Round
        )
        drawRoundRect(
            color, topLeft = Offset(c.x - s * 0.11f, size.height * 0.05f),
            size = Size(s * 0.22f, s * 0.09f), cornerRadius = CornerRadius(s * 0.03f)
        )
        drawLine(
            color, Offset(c.x - s * 0.13f, size.height * 0.10f), Offset(c.x - s * 0.22f, size.height * 0.17f),
            strokeWidth = stroke * 0.9f, cap = StrokeCap.Round
        )
        drawLine(
            color, Offset(c.x + s * 0.13f, size.height * 0.10f), Offset(c.x + s * 0.22f, size.height * 0.17f),
            strokeWidth = stroke * 0.9f, cap = StrokeCap.Round
        )
    }
}

@Composable
fun BagGlyph(
    modifier: Modifier = Modifier,
    color: Color,
    accent: Color = Color.Transparent,
    morph: Float = 1f,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val elapsed = morph.coerceIn(0f, 1f) * 570f
        val handleTravel = if (elapsed <= 190f) {
            decelerateCubic(elapsed / 190f)
        } else {
            1f - overshoot((elapsed - 190f) / 380f)
        }
        val bodyScaleY = if (elapsed <= 150f) {
            1f - 0.1f * accelerateCubic(elapsed / 150f)
        } else {
            0.9f + 0.1f * overshoot((elapsed - 150f) / 380f)
        }
        val stroke = w * 0.075f
        val left = w * 0.18f
        val right = w * 0.82f
        val top = h * 0.30f
        val bottom = h * 0.82f
        val bodyHeight = (bottom - top) * bodyScaleY
        val bodyTop = bottom - bodyHeight
        val panelShift = w * (70f / 960f) * handleTravel
        val corner = w * 0.10f
        val center = w * 0.5f
        val leftPanel = Path().apply {
            moveTo(center - panelShift, bodyTop)
            lineTo(left + corner - panelShift, bodyTop)
            quadraticTo(left - panelShift, bodyTop, left - panelShift, bodyTop + corner)
            lineTo(left - panelShift, bottom - corner)
            quadraticTo(left - panelShift, bottom, left + corner - panelShift, bottom)
            lineTo(center - panelShift, bottom)
        }
        val rightPanel = Path().apply {
            moveTo(center + panelShift, bodyTop)
            lineTo(right - corner + panelShift, bodyTop)
            quadraticTo(right + panelShift, bodyTop, right + panelShift, bodyTop + corner)
            lineTo(right + panelShift, bottom - corner)
            quadraticTo(right + panelShift, bottom, right - corner + panelShift, bottom)
            lineTo(center + panelShift, bottom)
        }
        drawPath(leftPanel, color, style = Stroke(stroke))
        drawPath(rightPanel, color, style = Stroke(stroke))
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.38f, h * 0.18f),
            size = Size(w * 0.24f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.05f),
            style = Stroke(stroke)
        )
        drawLine(color, Offset(w * 0.5f, top), Offset(w * 0.5f, bottom), strokeWidth = stroke * 0.8f)
        // little feet
        drawRect(accent, topLeft = Offset(left + w * 0.03f, bottom - h * 0.06f), size = Size(w * 0.10f, h * 0.075f))
        drawRect(accent, topLeft = Offset(right - w * 0.13f, bottom - h * 0.06f), size = Size(w * 0.10f, h * 0.075f))
    }
}

@Composable
fun GridGlyph(modifier: Modifier = Modifier, color: Color, accent: Color = color, morph: Float = 1f) {
    Canvas(modifier) {
        val s = size.minDimension
        val gap = s * 0.13f
        val cell = (s - gap) / 2f
        val r = CornerRadius(s * 0.045f)
        val cx = (s - cell * 2f - gap) / 2f
        val cy = (s - cell * 2f - gap) / 2f
        val elapsed = morph.coerceIn(0f, 1f) * 440f
        drawTile(color, cx, cy, cell, r, elapsed, 0f)
        drawTile(
            color.copy(alpha = color.alpha * 0.78f),
            cx + cell + gap,
            cy,
            cell,
            r,
            elapsed,
            90f
        )
        drawTile(accent, cx, cy + cell + gap, cell, r, elapsed, 180f)
        drawTile(
            accent.copy(alpha = accent.alpha * 0.78f),
            cx + cell + gap,
            cy + cell + gap,
            cell,
            r,
            elapsed,
            270f
        )
    }
}

@Composable
fun StatsGlyph(modifier: Modifier = Modifier, color: Color, accent: Color = color, morph: Float = 1f) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bar = w * 0.18f
        val gap = (w - bar * 3) / 2f
        val elapsed = morph.coerceIn(0f, 1f) * 540f
        val radius = CornerRadius(bar * 0.28f)
        drawBar(color, 0f, h, bar, h * 0.52f, radius, elapsed, 0f)
        drawBar(color, (bar + gap) * 2f, h, bar, h * 0.66f, radius, elapsed, 110f)
        drawBar(accent, bar + gap, h, bar, h * 0.88f, radius, elapsed, 220f)
    }
}

private fun DrawScope.drawTile(
    color: Color,
    x: Float,
    y: Float,
    cell: Float,
    cornerRadius: CornerRadius,
    elapsed: Float,
    delay: Float,
) {
    val localTime = elapsed - delay
    val alpha = (localTime / 140f).coerceIn(0f, 1f)
    val riseProgress = (localTime / 170f).coerceIn(0f, 1f)
    val rise = 4.dp.toPx() * (1f - decelerateCubic(riseProgress))
    drawRoundRect(
        color = color.copy(alpha = color.alpha * alpha),
        topLeft = Offset(x, y - rise),
        size = Size(cell, cell),
        cornerRadius = cornerRadius
    )
}

private fun DrawScope.drawBar(
    color: Color,
    x: Float,
    bottom: Float,
    width: Float,
    fullHeight: Float,
    cornerRadius: CornerRadius,
    elapsed: Float,
    delay: Float,
) {
    val localTime = elapsed - delay
    if (localTime < 0f) return
    val progress = overshoot((localTime / 320f).coerceIn(0f, 1f))
    val visibleHeight = fullHeight * (0.12f + 0.88f * progress)
    drawRoundRect(
        color = color,
        topLeft = Offset(x, bottom - visibleHeight),
        size = Size(width, visibleHeight),
        cornerRadius = cornerRadius
    )
}

private fun decelerateCubic(progress: Float): Float {
    val remaining = 1f - progress.coerceIn(0f, 1f)
    return 1f - remaining * remaining * remaining
}

private fun accelerateCubic(progress: Float): Float {
    val value = progress.coerceIn(0f, 1f)
    return value * value * value
}

private fun overshoot(progress: Float): Float {
    val shifted = progress.coerceIn(0f, 1f) - 1f
    return shifted * shifted * (3f * shifted + 2f) + 1f
}

@Composable
fun ParachuteGlyph(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.085f
        val canopy = Path().apply {
            moveTo(w * 0.12f, h * 0.46f)
            cubicTo(w * 0.16f, h * 0.12f, w * 0.84f, h * 0.12f, w * 0.88f, h * 0.46f)
            close()
        }
        drawPath(canopy, color, style = Stroke(stroke, cap = StrokeCap.Round))
        drawLine(color, Offset(w * 0.5f, h * 0.46f), Offset(w * 0.32f, h * 0.88f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.46f), Offset(w * 0.68f, h * 0.88f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.46f), Offset(w * 0.5f, h * 0.84f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawCircle(color, radius = w * 0.06f, center = Offset(w * 0.5f, h * 0.88f))
    }
}

@Composable
fun ProfileGlyph(modifier: Modifier = Modifier, background: Color, color: Color) {
    Canvas(modifier) {
        drawCircle(background)
        val w = size.width
        drawCircle(color, radius = w * 0.15f, center = Offset(w * 0.5f, w * 0.39f))
        val body = Path().apply {
            moveTo(w * 0.22f, w * 0.82f)
            cubicTo(w * 0.24f, w * 0.58f, w * 0.76f, w * 0.58f, w * 0.78f, w * 0.82f)
            close()
        }
        drawPath(body, color)
    }
}

@Composable
fun LockGlyph(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.11f
        val shackle = Path().apply {
            moveTo(w * 0.30f, h * 0.46f)
            lineTo(w * 0.30f, h * 0.35f)
            cubicTo(w * 0.30f, h * 0.08f, w * 0.70f, h * 0.08f, w * 0.70f, h * 0.35f)
            lineTo(w * 0.70f, h * 0.46f)
        }
        drawPath(shackle, color, style = Stroke(stroke, cap = StrokeCap.Round))
        drawRoundRect(
            color,
            topLeft = Offset(w * 0.16f, h * 0.42f),
            size = Size(w * 0.68f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.10f)
        )
        drawCircle(Color(0x33000000), radius = w * 0.055f, center = Offset(w * 0.5f, h * 0.63f))
    }
}

@Composable
fun PlayGlyph(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val h = size.height
        val path = Path().apply {
            moveTo(size.width * 0.28f, h * 0.16f)
            lineTo(size.width * 0.82f, h * 0.5f)
            lineTo(size.width * 0.28f, h * 0.84f)
            close()
        }
        drawPath(path, color)
    }
}

@Composable
fun StopGlyph(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val s = size.minDimension
        drawRoundRect(
            color,
            topLeft = Offset(s * 0.26f, s * 0.26f),
            size = Size(s * 0.48f, s * 0.48f),
            cornerRadius = CornerRadius(s * 0.05f)
        )
    }
}

/**
 * Vertical parachute token used in the top bar and the supply cards.
 */
@Composable
fun ChuteToken(
    modifier: Modifier = Modifier,
    background: Color,
    glyph: Color,
) {
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        Canvas(Modifier.matchParentSize()) { drawCircle(background) }
        ParachuteGlyph(Modifier.fillMaxSize(0.42f), glyph)
    }
}
