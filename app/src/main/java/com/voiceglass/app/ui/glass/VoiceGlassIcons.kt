package com.voiceglass.app.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Original geometric vector icons crafted specifically for VoiceGlass
 * (no SF Symbols or platform-proprietary icon sets).
 */
@Composable
fun GlassMicIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.095f

        // Capsule mic body
        val capWidth = w * 0.34f
        val capHeight = h * 0.46f
        val capLeft = (w - capWidth) / 2f
        val capTop = h * 0.14f
        drawRoundRect(
            color = tint,
            topLeft = Offset(capLeft, capTop),
            size = Size(capWidth, capHeight),
            cornerRadius = CornerRadius(capWidth / 2f, capWidth / 2f)
        )

        // Cradle arc
        val arcPath = Path().apply {
            val left = w * 0.23f
            val right = w * 0.77f
            val midY = h * 0.48f
            val bottomY = h * 0.72f
            moveTo(left, midY)
            cubicTo(left, bottomY, right, bottomY, right, midY)
        }
        drawPath(
            path = arcPath,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )

        // Stem & base
        drawLine(
            color = tint,
            start = Offset(w * 0.5f, h * 0.70f),
            end = Offset(w * 0.5f, h * 0.86f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.34f, h * 0.86f),
            end = Offset(w * 0.66f, h * 0.86f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun GlassStopIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val pad = this.size.width * 0.22f
        val side = this.size.width - pad * 2f
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad),
            size = Size(side, side),
            cornerRadius = CornerRadius(side * 0.24f, side * 0.24f)
        )
    }
}

@Composable
fun GlassCheckIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.20f, h * 0.52f)
            lineTo(w * 0.42f, h * 0.74f)
            lineTo(w * 0.82f, h * 0.28f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun GlassHomeIcon(tint: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.09f
        val roof = Path().apply {
            moveTo(w * 0.16f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.84f, h * 0.48f)
        }
        drawPath(roof, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val body = Path().apply {
            moveTo(w * 0.26f, h * 0.44f)
            lineTo(w * 0.26f, h * 0.82f)
            lineTo(w * 0.74f, h * 0.82f)
            lineTo(w * 0.74f, h * 0.44f)
        }
        drawPath(body, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun GlassSlidersIcon(tint: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.09f
        listOf(0.30f to 0.62f, 0.52f to 0.36f, 0.74f to 0.68f).forEach { (yFrac, knobX) ->
            val y = h * yFrac
            drawLine(tint, Offset(w * 0.16f, y), Offset(w * 0.84f, y), strokeWidth = stroke, cap = StrokeCap.Round)
            drawCircle(tint, radius = w * 0.09f, center = Offset(w * knobX, y))
        }
    }
}

@Composable
fun GlassHistoryIcon(tint: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.09f
        drawCircle(
            color = tint,
            radius = w * 0.34f,
            center = Offset(w * 0.5f, h * 0.5f),
            style = Stroke(width = stroke)
        )
        drawLine(tint, Offset(w * 0.5f, h * 0.30f), Offset(w * 0.5f, h * 0.52f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.5f, h * 0.52f), Offset(w * 0.66f, h * 0.60f), stroke, StrokeCap.Round)
    }
}
