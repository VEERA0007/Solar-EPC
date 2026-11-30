package com.solarframe.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.solarframe.app.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The title block of every screen, drawn like a drawing-sheet title block: a steel plate with the sheet number, the screen name in
 * engineering lettering, a small animated picture, and a roof truss along the bottom edge whose joints take turns to light up.
 */
@Composable
fun ScreenBanner(title: String, subtitle: String) {
    val names = listOf("Your site", "Roof", "3D view", "Project", "Design", "Shading", "Finish")
    val art = names.indexOf(title).let { if (it < 0) 7 else it }
    val t by rememberInfiniteTransition(label = "banner").animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp).clip(PlateShape)
            .background(Brush.linearGradient(listOf(Palette.Sun.copy(alpha = 0.16f), MaterialTheme.colorScheme.surfaceVariant, Palette.Sky.copy(alpha = 0.14f))))
            .border(1.5.dp, Brush.linearGradient(listOf(SteelLight.copy(alpha = 0.6f), SteelDark.copy(alpha = 0.6f))), PlateShape).bolts(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, top = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("SHEET %02d / 07".format(minOf(art + 1, 7)), style = MaterialTheme.typography.labelSmall, color = Palette.Sun)
                Text(title.uppercase(), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Canvas(Modifier.size(88.dp)) { drawArt(art, t) }
        }
        Canvas(Modifier.fillMaxWidth().height(26.dp).padding(horizontal = 6.dp)) { drawTruss(t) }
    }
}

/** A Pratt truss strip: chords, verticals and diagonals in steel, with a wave of light running along the joints. */
private fun DrawScope.drawTruss(t: Float) {
    val w = size.width; val top = 5f; val bot = size.height - 5f
    val n = 14; val dx = w / n
    drawLine(SteelMid, Offset(0f, top), Offset(w, top), 3f); drawLine(SteelMid, Offset(0f, bot), Offset(w, bot), 3f)
    for (i in 0..n) {
        val x = i * dx
        drawLine(SteelDark, Offset(x, top), Offset(x, bot), 2f)
        if (i < n) drawLine(SteelDark, Offset(x, if (i % 2 == 0) top else bot), Offset(x + dx, if (i % 2 == 0) bot else top), 2f)
    }
    for (i in 0..n) {
        val glow = (1f - kotlin.math.abs(((t * (n + 6)) - i - 3f)) / 3f).coerceIn(0f, 1f)
        val p = Offset(i * dx, top)
        drawCircle(Palette.Sun.copy(alpha = 0.25f * glow), 9f * glow + 3f, p)
        drawCircle(lerp(SteelLight, Palette.Sun, glow), 3.2f, p)
        drawCircle(SteelMid, 2.6f, Offset(i * dx, bot))
    }
}

private val Soft = Color(0xFFBFD7FF)

private fun DrawScope.drawArt(kind: Int, t: Float) {
    val w = size.width; val h = size.height; val c = center
    val tau = (2 * PI).toFloat()
    when (kind) {
        0 -> { // a pin with rings spreading out of it
            for (k in 0 until 3) {
                val p = (t + k / 3f) % 1f
                drawCircle(Palette.Sky.copy(alpha = (1f - p) * 0.55f), w * (0.12f + 0.38f * p), c + Offset(0f, h * 0.12f), style = Stroke(3f))
            }
            val pin = Path().apply { moveTo(c.x, c.y + h * 0.2f); cubicTo(c.x - w * 0.3f, c.y - h * 0.02f, c.x - w * 0.2f, c.y - h * 0.3f, c.x, c.y - h * 0.3f); cubicTo(c.x + w * 0.2f, c.y - h * 0.3f, c.x + w * 0.3f, c.y - h * 0.02f, c.x, c.y + h * 0.2f); close() }
            drawPath(pin, Brush.verticalGradient(listOf(Palette.Sun, Palette.SunDeep)))
            drawCircle(Color.White, w * 0.07f, c - Offset(0f, h * 0.1f))
        }
        1 -> { // roof tiles lighting up one after another
            val n = 3; val g = w * 0.06f; val s = (w * 0.86f - g * (n - 1)) / n
            for (i in 0 until n) for (j in 0 until n) {
                val k = i * n + j
                val on = ((t * 9f - k + 9f) % 9f).let { if (it < 1.5f) 1f - it / 1.5f else 0f }
                drawRoundRect(Color(0xFF3B82F6).copy(alpha = 0.35f + 0.55f * on), Offset(w * 0.07f + i * (s + g), h * 0.07f + j * (s + g)), Size(s, s), CornerRadius(7f))
            }
        }
        2 -> { // a cube turning about its vertical axis
            val a = t * tau; val r = w * 0.27f
            fun pt(x: Float, y: Float, z: Float): Offset {
                val rx = x * cos(a) - z * sin(a); val rz = x * sin(a) + z * cos(a)
                val k = 1f / (1f + rz * 0.18f)
                return Offset(c.x + rx * r * k, c.y + (y * 0.9f + rz * 0.35f) * r * k)
            }
            val v = listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)
            val top = v.map { pt(it.first, -1f, it.second) }; val bot = v.map { pt(it.first, 1f, it.second) }
            for (i in 0 until 4) {
                val j = (i + 1) % 4
                drawLine(Palette.Sky, top[i], top[j], 4f, StrokeCap.Round); drawLine(Palette.Sky.copy(alpha = 0.6f), bot[i], bot[j], 3f, StrokeCap.Round)
                drawLine(Palette.Sun, top[i], bot[i], 4f, StrokeCap.Round)
            }
        }
        3 -> { // sliders
            for (i in 0 until 3) {
                val y = h * (0.25f + 0.25f * i)
                drawLine(Soft.copy(alpha = 0.35f), Offset(w * 0.1f, y), Offset(w * 0.9f, y), 7f, StrokeCap.Round)
                val kx = w * (0.2f + 0.6f * (0.5f + 0.5f * sin(t * tau + i * 2f)))
                drawLine(Palette.Sun, Offset(w * 0.1f, y), Offset(kx, y), 7f, StrokeCap.Round)
                drawCircle(Color.White, 9f, Offset(kx, y)); drawCircle(Palette.SunDeep, 5f, Offset(kx, y))
            }
        }
        4 -> { // a truss with a load pulsing on it
            val l = Offset(w * 0.08f, h * 0.78f); val r = Offset(w * 0.92f, h * 0.78f); val a = Offset(c.x, h * 0.2f)
            val mid = Offset(c.x, h * 0.78f)
            for ((p, q) in listOf(l to a, a to r, l to r, a to mid, l to Offset(c.x, h * 0.78f))) drawLine(Palette.Sky, p, q, 4f, StrokeCap.Round)
            val pulse = 0.5f + 0.5f * sin(t * tau)
            for (p in listOf(l, a, r, mid)) { drawCircle(Palette.Sun.copy(alpha = 0.3f * pulse), 14f, p); drawCircle(Palette.Sun, 6f, p) }
            drawLine(Palette.Bad.copy(alpha = 0.5f + 0.5f * pulse), Offset(c.x, 0f), Offset(c.x, h * 0.14f + 6f * pulse), 4f, StrokeCap.Round)
        }
        5 -> { // a shadow sweeping over a panel, sun above
            drawCircle(Palette.Sun, w * 0.11f, Offset(w * 0.2f + w * 0.6f * t, h * 0.2f))
            drawCircle(Palette.Sun.copy(alpha = 0.25f), w * 0.2f, Offset(w * 0.2f + w * 0.6f * t, h * 0.2f))
            val px = w * 0.1f; val pw = w * 0.8f
            drawRoundRect(Color(0xFF3B82F6), Offset(px, h * 0.5f), Size(pw, h * 0.32f), CornerRadius(8f))
            val sx = px + (pw + w * 0.3f) * ((t + 0.5f) % 1f) - w * 0.3f
            val x0 = max(px, sx); val x1 = min(px + pw, sx + w * 0.3f)
            if (x1 > x0) drawRoundRect(Color.Black.copy(alpha = 0.5f), Offset(x0, h * 0.5f), Size(x1 - x0, h * 0.32f), CornerRadius(4f))
            for (k in 1 until 4) drawLine(Color.White.copy(alpha = 0.5f), Offset(px + pw * k / 4f, h * 0.5f), Offset(px + pw * k / 4f, h * 0.82f), 2f)
        }
        6 -> { // a progress ring closing on a tick
            val p = min(1f, t * 1.4f)
            drawCircle(Soft.copy(alpha = 0.3f), w * 0.36f, c, style = Stroke(8f))
            drawArc(Palette.Good, -90f, 360f * p, false, c - Offset(w * 0.36f, w * 0.36f), Size(w * 0.72f, w * 0.72f), style = Stroke(8f, cap = StrokeCap.Round))
            if (p > 0.7f) {
                val q = ((p - 0.7f) / 0.3f).coerceIn(0f, 1f)
                val a = Offset(w * 0.34f, h * 0.52f); val b = Offset(w * 0.46f, h * 0.64f); val d = Offset(w * 0.68f, h * 0.38f)
                drawLine(Palette.Good, a, a + (b - a) * min(1f, q * 2f), 8f, StrokeCap.Round)
                if (q > 0.5f) drawLine(Palette.Good, b, b + (d - b) * ((q - 0.5f) * 2f), 8f, StrokeCap.Round)
            }
        }
        else -> { // bars growing
            for (i in 0 until 4) {
                val g = (0.35f + 0.65f * (0.5f + 0.5f * sin(t * tau - i * 0.9f)))
                val bh = h * 0.7f * g
                drawRoundRect(Brush.verticalGradient(listOf(Palette.Sun, Palette.SunDeep), h - bh, h), Offset(w * (0.12f + 0.21f * i), h * 0.9f - bh), Size(w * 0.15f, bh), CornerRadius(8f))
            }
        }
    }
}
