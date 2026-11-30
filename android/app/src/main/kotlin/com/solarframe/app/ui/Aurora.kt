package com.solarframe.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.solarframe.app.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The living backdrop of the whole app: three soft colour glows drifting slowly, so glass cards always have something to float over. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier.fillMaxSize()) {
    val t = rememberInfiniteTransition(label = "aurora")
    val a by t.animateFloat(0f, 1f, infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart), label = "a")
    val b by t.animateFloat(0f, 1f, infiniteRepeatable(tween(34_000, easing = LinearEasing), RepeatMode.Restart), label = "b")
    val c by t.animateFloat(0f, 1f, infiniteRepeatable(tween(42_000, easing = LinearEasing), RepeatMode.Restart), label = "c")
    val base = MaterialTheme.colorScheme.background
    val dark = base.luminance() < 0.5f
    val k = if (dark) 1f else 1.5f
    Canvas(modifier) {
        drawRect(base)
        fun glow(col: Color, alpha: Float, cx: Float, cy: Float, r: Float) =
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = alpha * k), Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
        val w = size.width; val h = size.height
        val tau = (2 * PI).toFloat()
        glow(Palette.Sun, 0.17f, w * (0.15f + 0.25f * (0.5f + 0.5f * sin(a * tau))), h * (0.10f + 0.12f * cos(a * tau)), w * 0.85f)
        glow(Palette.Sky, 0.15f, w * (0.85f - 0.25f * (0.5f + 0.5f * cos(b * tau))), h * (0.45f + 0.15f * sin(b * tau)), w * 0.95f)
        glow(Palette.Teal, 0.11f, w * (0.3f + 0.3f * sin(c * tau)), h * (0.92f - 0.10f * cos(c * tau)), w * 0.9f)
    }
}
