package com.solarframe.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solarframe.app.ui.PrimaryButton
import com.solarframe.app.ui.SoftButton
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val WAYPOINTS = listOf(
    "SITE" to "Pin the location, load your drawing, 360° video or satellite view.",
    "ROOF" to "Trace roof areas and obstacles, or tap an object to auto-select it.",
    "3D" to "Columns, rafters and purlins in 3D with dimensions and a moving sun.",
    "SETUP" to "Modules, tilt, rows and the wind and structure inputs.",
    "DESIGN" to "Layout and structural check for every block, with live utilisation.",
    "SHADE" to "Hour by hour shadow loss, PVsyst style, with DAE and CSV export.",
    "FINISH" to "DXF drawing, inspection checklist and survey complete.",
)

/**
 * The welcome screen is not a list: it is one day of sun. The route of the survey is laid out as the sun's path across the sky,
 * seven waypoints on the arc. Drag the sun along it; the sky changes with the hour and the panels on the horizon catch the light.
 */
@Composable
fun WelcomeScreen(projectName: String, hasProject: Boolean, onStart: () -> Unit, onContinue: () -> Unit) {
    val t = remember { Animatable(0.03f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { t.animateTo(0.5f, tween(2600, easing = FastOutSlowInEasing)) }
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.85f, targetValue = 1.2f, animationSpec = infiniteRepeatable(tween(2000), RepeatMode.Reverse), label = "glow",
    )
    val density = LocalDensity.current

    BoxWithConstraints(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectDragGestures(onDragStart = { scope.launch { t.stop() } }) { change, drag ->
                change.consume()
                scope.launch { t.snapTo((t.value + drag.x / size.width).coerceIn(0.02f, 0.98f)) }
            }
        },
    ) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val horizon = hPx * 0.62f
        val arcRx = wPx * 0.42f
        val arcH = hPx * 0.30f
        val cx = wPx / 2f
        fun px(u: Float) = cx + arcRx * (2f * u - 1f)
        fun py(u: Float) = horizon - arcH * sin(PI.toFloat() * u)

        val day = sin(PI.toFloat() * t.value).coerceIn(0f, 1f)
        val skyTop = lerp(Color(0xFF141A3F), Color(0xFF2478CC), day)
        val skyBottom = lerp(Color(0xFFFF7A3C), Color(0xFFBDE4FF), day)
        val active = WAYPOINTS.indices.minByOrNull { abs((it + 0.5f) / WAYPOINTS.size - t.value) } ?: 0

        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(skyTop, skyBottom), 0f, horizon))
            // faint survey grid in the sky
            val g = 38.dp.toPx()
            var gx = 0f
            while (gx < size.width) { drawLine(Color.White.copy(alpha = 0.05f), Offset(gx, 0f), Offset(gx, horizon), 1f); gx += g }
            var gy = horizon
            while (gy > 0f) { drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, gy), Offset(size.width, gy), 1f); gy -= g }

            // the sun's path
            val arc = Path()
            for (i in 0..80) {
                val u = i / 80f
                if (i == 0) arc.moveTo(px(u), py(u)) else arc.lineTo(px(u), py(u))
            }
            drawPath(arc, Color.White.copy(alpha = 0.55f), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))))

            // sun, with a breathing glow
            val sx = px(t.value); val sy = py(t.value)
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFD36B).copy(alpha = 0.75f), Color.Transparent), Offset(sx, sy), 90.dp.toPx() * pulse),
                90.dp.toPx() * pulse, Offset(sx, sy),
            )
            drawCircle(Brush.linearGradient(listOf(Color(0xFFFFE08A), Color(0xFFFF9A1F)), Offset(sx, sy - 24.dp.toPx()), Offset(sx, sy + 24.dp.toPx())), 22.dp.toPx(), Offset(sx, sy))

            // waypoints on the arc
            WAYPOINTS.indices.forEach { i ->
                val u = (i + 0.5f) / WAYPOINTS.size
                val c = Offset(px(u), py(u))
                val lit = t.value >= u
                drawCircle(if (lit) Color(0xFFFFB020) else Color(0xFF0B1220).copy(alpha = 0.55f), 12.dp.toPx(), c)
                drawCircle(Color.White.copy(alpha = if (i == active) 1f else 0.7f), 12.dp.toPx(), c, style = Stroke(if (i == active) 3.dp.toPx() else 1.5.dp.toPx()))
            }

            // ground, a roof frame and a row of modules catching the light
            drawRect(Brush.verticalGradient(listOf(Color(0xFF0C1526), Color(0xFF060B16)), horizon, size.height), Offset(0f, horizon), androidx.compose.ui.geometry.Size(size.width, size.height - horizon))
            drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, horizon), Offset(size.width, horizon), 2.dp.toPx())
            val panel = lerp(Color(0xFF16305C), Color(0xFF5EC8F2), day)
            val n = 6
            val pw = size.width * 0.13f
            val gap = size.width * 0.018f
            val x0 = (size.width - (n * pw + (n - 1) * gap)) / 2f
            val ty = horizon + 16.dp.toPx(); val by = horizon + 52.dp.toPx(); val slant = 10.dp.toPx()
            for (k in 0 until n) {
                val l = x0 + k * (pw + gap)
                val p = Path().apply { moveTo(l + slant, ty); lineTo(l + pw + slant, ty); lineTo(l + pw, by); lineTo(l, by); close() }
                drawPath(p, panel)
                drawPath(p, Color.White.copy(alpha = 0.6f), style = Stroke(1.dp.toPx()))
                for (q in 1..3) { val f = q / 4f; drawLine(Color.White.copy(alpha = 0.25f), Offset(l + slant + pw * f - slant * 0f, ty), Offset(l + pw * f, by), 1f) }
                drawLine(Color.White.copy(alpha = 0.25f), Offset(l + slant / 2, (ty + by) / 2), Offset(l + pw + slant / 2, (ty + by) / 2), 1f)
            }
            // rafter lines under the modules
            drawLine(Color(0xFF8DA2BE), Offset(x0 - 12.dp.toPx(), by + 6.dp.toPx()), Offset(size.width - x0 + 12.dp.toPx(), by + 6.dp.toPx()), 4.dp.toPx())
            for (k in 0..n) {
                val l = x0 + k * (pw + gap) - gap / 2
                drawLine(Color(0xFF8DA2BE), Offset(l, by + 6.dp.toPx()), Offset(l, by + 40.dp.toPx()), 3.dp.toPx())
            }
        }

        // waypoint numbers and names
        WAYPOINTS.forEachIndexed { i, w ->
            val u = (i + 0.5f) / WAYPOINTS.size
            val xd = with(density) { px(u).toDp() }
            val yd = with(density) { py(u).toDp() }
            Box(Modifier.offset(xd - 12.dp, yd - 12.dp).size(24.dp), contentAlignment = Alignment.Center) {
                Text("${i + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (t.value >= u) Color(0xFF0B1220) else Color.White)
            }
            Text(
                w.first, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, maxLines = 1,
                modifier = Modifier.offset(xd - 28.dp, yd - 32.dp).width(56.dp),
            )
        }

        // title and the step the sun is on
        Column(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("SOLARFRAME", fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp, color = Color.White)
            Text("one day of sun, seven steps", fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(top = 4.dp))
            Crossfade(targetState = active, animationSpec = tween(250), label = "wp-info") { a ->
                Text(
                    "${a + 1}  ·  ${WAYPOINTS[a].second}", fontSize = 13.sp, textAlign = TextAlign.Center, color = Color.White,
                    modifier = Modifier.padding(top = 18.dp),
                )
            }
        }

        // launch controls on the ground
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("drag the sun along its path", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            PrimaryButton("Start a new site", onClick = onStart, icon = Icons.Rounded.RocketLaunch)
            if (hasProject) SoftButton("Continue with “$projectName”", onClick = onContinue)
        }
    }
}
