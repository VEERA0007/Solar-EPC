package com.solarframe.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Cyan = Color(0xFF5CF2FF)
private val Amber = Color(0xFFFFC14D)

/**
 * A small liquid-glass, robotic-style compass for every map, drawing and 3D view.
 *
 * [headingDeg] is how far north is turned clockwise from straight up on the picture it sits on (0 for a north-up map, the
 * camera yaw in the 3D view). The dial turns with a servo-like spring. [sunAzDeg], when given, adds an amber marker on the
 * rim where the sun is (compass bearing, clockwise from north).
 */
@Composable
fun RoboCompass(modifier: Modifier = Modifier, headingDeg: Float = 0f, sunAzDeg: Float? = null, size: Dp = 60.dp) {
    val heading by animateFloatAsState(headingDeg, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), label = "compass-heading")
    val glow by rememberInfiniteTransition(label = "compass-glow").animateFloat(0.55f, 1f, infiniteRepeatable(tween(1500), RepeatMode.Reverse), label = "glow")
    val measurer = rememberTextMeasurer()
    Canvas(modifier.size(size)) {
        val c = center
        val r = this.size.minDimension / 2f * 0.94f
        val rad = { deg: Float -> (deg * PI / 180.0).toFloat() }
        fun at(deg: Float, dist: Float) = Offset(c.x + dist * sin(rad(deg)), c.y - dist * cos(rad(deg)))

        // soft shadow, then the dark glass body
        drawCircle(Color.Black.copy(alpha = 0.30f), r, c + Offset(0f, r * 0.09f))
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFF3D4D63).copy(alpha = 0.66f), Color(0xFF0A111E).copy(alpha = 0.86f)), c - Offset(r * 0.25f, r * 0.3f), r * 1.35f),
            r, c,
        )
        // chrome rim
        drawCircle(
            Brush.sweepGradient(listOf(Color(0xFFF6FBFF), Color(0xFF7B889C), Color(0xFFE9F1FF), Color(0xFF566176), Color(0xFFF6FBFF)), c),
            r - r * 0.045f, c, style = Stroke(r * 0.09f),
        )
        // segmented inner ring, like a servo encoder
        drawCircle(Cyan.copy(alpha = 0.32f), r * 0.60f, c, style = Stroke(r * 0.035f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * 0.07f, r * 0.09f))))

        rotate(heading, c) {
            for (i in 0 until 36) {
                val major = i % 9 == 0; val mid = i % 3 == 0
                val len = if (major) r * 0.20f else if (mid) r * 0.13f else r * 0.07f
                val a = rad(i * 10f)
                val p1 = Offset(c.x + r * 0.80f * sin(a), c.y - r * 0.80f * cos(a))
                val p2 = Offset(c.x + (r * 0.80f - len) * sin(a), c.y - (r * 0.80f - len) * cos(a))
                drawLine(if (i == 0) Cyan else Color.White.copy(alpha = if (major) 0.85f else 0.45f), p1, p2, if (major) r * 0.045f else r * 0.025f, StrokeCap.Round)
            }
            // needle: a glowing north blade and a silver south blade
            val w = r * 0.11f; val tip = r * 0.54f
            val north = Path().apply { moveTo(c.x, c.y - tip); lineTo(c.x + w, c.y); lineTo(c.x - w, c.y); close() }
            val south = Path().apply { moveTo(c.x, c.y + tip * 0.8f); lineTo(c.x + w, c.y); lineTo(c.x - w, c.y); close() }
            drawPath(south, Brush.verticalGradient(listOf(Color(0xFFB9C4D6), Color(0xFF4B566A)), c.y, c.y + tip))
            val halo = Path().apply { moveTo(c.x, c.y - tip - r * 0.06f); lineTo(c.x + w * 1.9f, c.y); lineTo(c.x - w * 1.9f, c.y); close() }
            drawPath(halo, Cyan.copy(alpha = 0.18f * glow))
            drawPath(north, Brush.verticalGradient(listOf(Cyan.copy(alpha = glow), Color(0xFF1B8FA0)), c.y - tip, c.y))
        }

        // letters stay upright while the dial turns under them
        val style = { col: Color -> TextStyle(color = col, fontSize = (r * 0.30f).toSp(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
        listOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f).forEach { (t, d) ->
            val lay = measurer.measure(t, style(if (t == "N") Cyan else Color.White.copy(alpha = 0.7f)))
            val p = at(heading + d, r * 0.88f - r * 0.0f)
            if (t == "N") drawCircle(Cyan.copy(alpha = 0.16f * glow), r * 0.2f, p)
            drawText(lay, topLeft = Offset(p.x - lay.size.width / 2f, p.y - lay.size.height / 2f))
        }

        // centre cap
        drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFF8793A6), Color(0xFF3C4658)), c - Offset(r * 0.03f, r * 0.04f), r * 0.16f), r * 0.12f, c)

        // sun marker on the rim
        sunAzDeg?.let { az ->
            val p = at(heading + az, r * 0.80f)
            drawCircle(Amber.copy(alpha = 0.28f), r * 0.17f, p)
            drawCircle(Amber, r * 0.085f, p)
        }

        // glass highlight over the top half
        drawOval(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.Transparent), c.y - r, c.y),
            Offset(c.x - r * 0.78f, c.y - r * 0.96f), Size(r * 1.56f, r * 0.9f),
        )
        drawArc(Color.White.copy(alpha = 0.4f), 200f, 70f, false, Offset(c.x - r * 0.92f, c.y - r * 0.92f), Size(r * 1.84f, r * 1.84f), style = Stroke(r * 0.05f, cap = StrokeCap.Round))
    }
}
