package com.kaizenly.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun TimerGlyph(modifier: Modifier = Modifier, color: Color, accent: Color = color) {
    Canvas(modifier) {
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
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.075f
        val left = w * 0.18f
        val right = w * 0.82f
        val top = h * 0.30f
        val bottom = h * 0.82f
        val body = Size(right - left, bottom - top)
        drawRoundRect(
            color = color,
            topLeft = Offset(left, top),
            size = body,
            cornerRadius = CornerRadius(w * 0.10f),
            style = Stroke(stroke)
        )
        // handle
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
fun GridGlyph(modifier: Modifier = Modifier, color: Color, accent: Color = color) {
    Canvas(modifier) {
        val s = size.minDimension
        val gap = s * 0.13f
        val cell = (s - gap) / 2f
        val r = CornerRadius(s * 0.045f)
        drawRoundRect(color, Offset(0f, 0f), Size(cell, cell), r)
        drawRoundRect(color, Offset(cell + gap, 0f), Size(cell, cell), r)
        drawRoundRect(accent, Offset(0f, cell + gap), Size(cell, cell), r)
        drawRoundRect(accent, Offset(cell + gap, cell + gap), Size(cell, cell), r)
    }
}

@Composable
fun StatsGlyph(modifier: Modifier = Modifier, color: Color, accent: Color = color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bar = w * 0.18f
        val gap = (w - bar * 3) / 2f
        drawRoundRect(color, Offset(0f, h * 0.52f), Size(bar, h * 0.48f), CornerRadius(bar * 0.28f))
        drawRoundRect(accent, Offset(bar + gap, h * 0.12f), Size(bar, h * 0.88f), CornerRadius(bar * 0.28f))
        drawRoundRect(color, Offset((bar + gap) * 2f, h * 0.34f), Size(bar, h * 0.66f), CornerRadius(bar * 0.28f))
    }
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
