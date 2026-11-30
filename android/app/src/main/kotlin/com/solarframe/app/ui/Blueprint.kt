package com.solarframe.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The shape of every steel plate in the app: two corners cut like a gusset plate. */
val PlateShape = CutCornerShape(topStart = 22.dp, bottomEnd = 22.dp)
val PlateSmall = CutCornerShape(topStart = 11.dp, bottomEnd = 11.dp)

val SteelLight = Color(0xFFD5DEEC)
val SteelMid = Color(0xFF8795AB)
val SteelDark = Color(0xFF3B4A61)

/** A drafting-sheet backdrop: a fine engineering grid, registration marks in the corners and a slow scan line passing over the sheet. */
@Composable
fun BlueprintBackground(modifier: Modifier = Modifier.fillMaxSize()) {
    val base = MaterialTheme.colorScheme.background
    val dark = base.luminance() < 0.5f
    val line = if (dark) Color(0xFF7FB6FF) else Color(0xFF2B5FA8)
    Canvas(modifier) {
        drawRect(base)
        val step = 24.dp.toPx()
        var i = 0; var x = 0f
        while (x <= size.width) { drawLine(line.copy(alpha = if (i % 5 == 0) 0.11f else 0.05f), Offset(x, 0f), Offset(x, size.height), 1f); x += step; i++ }
        i = 0; var y = 0f
        while (y <= size.height) { drawLine(line.copy(alpha = if (i % 5 == 0) 0.11f else 0.05f), Offset(0f, y), Offset(size.width, y), 1f); y += step; i++ }
        drawRect(Brush.radialGradient(listOf(Color.Transparent, base.copy(alpha = 0.65f)), center, size.maxDimension * 0.75f))
        val m = 14.dp.toPx(); val L = 18.dp.toPx(); val c = line.copy(alpha = 0.35f)
        for ((cx, cy, sx, sy) in listOf(listOf(m, m, 1f, 1f), listOf(size.width - m, m, -1f, 1f), listOf(m, size.height - m, 1f, -1f), listOf(size.width - m, size.height - m, -1f, -1f))) {
            drawLine(c, Offset(cx, cy), Offset(cx + sx * L, cy), 2f); drawLine(c, Offset(cx, cy), Offset(cx, cy + sy * L), 2f)
        }
    }
    val t by rememberInfiniteTransition(label = "scan").animateFloat(0f, 1f, infiniteRepeatable(tween(11_000, easing = LinearEasing), RepeatMode.Restart), label = "scan")
    Canvas(modifier) {
        val y = size.height * t
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, line.copy(alpha = 0.10f), Color.Transparent), y - 60f, y + 60f), Offset(0f, y - 60f), androidx.compose.ui.geometry.Size(size.width, 120f))
    }
}

/** Bolt heads on the two uncut corners of a plate. */
fun Modifier.bolts(inset: Dp = 10.dp, radius: Dp = 3.2.dp): Modifier = drawWithContent {
    drawContent()
    val i = inset.toPx(); val r = radius.toPx()
    for (p in listOf(Offset(size.width - i, i), Offset(i, size.height - i))) boltHead(p, r)
}

fun DrawScope.boltHead(p: Offset, r: Float) {
    drawCircle(Brush.radialGradient(listOf(SteelLight, SteelMid, SteelDark), p - Offset(r * 0.3f, r * 0.3f), r * 1.6f), r, p)
    drawCircle(SteelDark.copy(alpha = 0.8f), r, p, style = Stroke(1f))
    drawLine(SteelDark, p - Offset(r * 0.6f, r * 0.2f), p + Offset(r * 0.6f, -r * 0.2f), 1.4f)
}

fun boltHeadAt(scope: DrawScope, p: Offset, r: Float) = scope.boltHead(p, r)
