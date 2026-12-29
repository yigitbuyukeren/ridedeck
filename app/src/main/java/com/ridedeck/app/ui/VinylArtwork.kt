package com.ridedeck.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform

internal fun Modifier.vinylBackground(expanded: Boolean, day: Boolean) = drawWithCache {
    val base = Brush.linearGradient(
        colors = if (day) {
            listOf(Color(0xFFFFD6D1), Color(0xFFF8E4E9), Color(0xFFE1E9FF))
        } else {
            listOf(Color(0xFF542C42), Color(0xFF2E233A), Color(0xFF161C32))
        },
        end = Offset(size.width * 0.92f, size.height * 0.65f),
    )
    val glow = Brush.radialGradient(
        colors = listOf(if (day) Color(0x6AFFA68E) else Color(0xD9954051), Color(0x00954051)),
        center = Offset(0f, size.height),
        radius = size.width * if (expanded) 0.65f else 0.55f,
    )
    onDrawBehind {
        drawRect(base)
        drawRect(glow)
    }
}

/** The left edge intentionally bleeds past the card. All details share a square 500-unit canvas. */
@Composable
internal fun VinylArtwork(expanded: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val diameter = size.width * if (expanded) 1.075f else 1.31f
        val x = size.width * (if (expanded) 0.9125f else 0.88f) - diameter
        val y = (size.height - diameter) / 2f + diameter * 0.05f
        withTransform({
            translate(x, y)
            scale(diameter / 500f, diameter / 500f, pivot = Offset.Zero)
        }) {
            drawRecord()
            drawSunsetLabel()
        }
    }
}

private val spindle = Offset(250f, 250f)

private fun DrawScope.drawRecord() {
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFF282239), 0.59f to Color(0xFF0D0E1A),
            0.97f to Color(0xFF151326), 1f to Color(0xFF080E1D),
            center = spindle, radius = 247f,
        ),
        radius = 247f, center = spindle,
    )
    drawCircle(Color(0x47FFBDC6), 247f, spindle, style = Stroke(3f))
    repeat(23) { groove ->
        drawCircle(
            Color(0x29C0BBFC), 116f + 5.4f * groove, spindle,
            style = Stroke(if (groove % 6 == 0) 1.8f else 0.85f),
        )
    }
    fun reflection(angle: Float, sweep: Float, opacity: Float) {
        drawArc(
            Color(0xFFE1D6FF), angle, sweep, useCenter = true,
            topLeft = Offset(5f, 5f), size = Size(490f, 490f), alpha = opacity,
        )
    }
    reflection(236f, 29f, 0.08f)
    reflection(324f, 8f, 0.05f)
    reflection(29f, 37f, 0.075f)
}

private fun DrawScope.drawSunsetLabel() {
    val label = Path().apply { addOval(Rect(spindle, 104f)) }
    clipPath(label) {
        drawCircle(
            Brush.verticalGradient(listOf(Color(0xFFFF946D), Color(0xFFE64C73)), 146f, 354f),
            radius = 104f, center = spindle,
        )
        drawCircle(Color(0xFFFFE4AF), 35f, Offset(288f, 197f))
        drawPath(Path().apply {
            moveTo(136f, 267f)
            lineTo(182f, 236f)
            lineTo(198f, 243f)
            lineTo(236f, 215f)
            lineTo(276f, 240f)
            lineTo(314f, 227f)
            lineTo(370f, 267f)
            lineTo(370f, 357f)
            lineTo(136f, 357f)
            close()
        }, Color(0xFF923D63))
        drawPath(Path().apply {
            moveTo(142f, 256f)
            lineTo(182f, 270f)
            lineTo(251f, 242f)
            lineTo(287f, 257f)
            lineTo(359f, 246f)
            lineTo(359f, 357f)
            lineTo(142f, 357f)
            close()
        }, Color(0xFF622951))
        drawPath(Path().apply {
            moveTo(133f, 282f)
            lineTo(202f, 278f)
            lineTo(259f, 265f)
            lineTo(363f, 298f)
            lineTo(363f, 358f)
            lineTo(133f, 358f)
            close()
        }, Color(0xFF39213F))
        drawPath(Path().apply {
            moveTo(236f, 356f)
            lineTo(270f, 269f)
            lineTo(260f, 268f)
            lineTo(200f, 356f)
            close()
        }, Color(0xFFFF9D8A))
    }
    drawCircle(Color(0xFF160F23), 15f, spindle)
    drawCircle(Color(0xFFFFC1AD), 15f, spindle, style = Stroke(4f))
}
