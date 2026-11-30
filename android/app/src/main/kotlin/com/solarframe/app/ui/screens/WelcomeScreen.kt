package com.solarframe.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.solarframe.app.ui.PrimaryButton
import com.solarframe.app.ui.SoftButton
import com.solarframe.app.ui.Stagger
import com.solarframe.app.ui.bounceClick
import com.solarframe.app.ui.theme.Palette
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

private data class Step(val icon: ImageVector, val title: String, val text: String)

private val STEPS = listOf(
    Step(Icons.Rounded.MyLocation, "Go to the site", "Live GPS or typed coordinates, plus your 360° video and measured drawing."),
    Step(Icons.Rounded.Public, "Measure from the drawing", "Set the scale on your drawing, or trace on the satellite picture."),
    Step(Icons.Rounded.GridView, "Draw the roof and walkways", "Rotate boxes to fit angled roofs, add tanks, parapets and walkways."),
    Step(Icons.Rounded.Engineering, "See it in 3D", "Real columns, rafters and purlins with dimensions, and a moving sun."),
    Step(Icons.Rounded.Engineering, "Shadow analysis", "Hour by hour, with bypass diodes and sky light, PVsyst style."),
    Step(Icons.Rounded.Public, "Hand over and inspect", "AutoCAD and PVsyst files, the inspection checklist, survey complete."),
)

@Composable
fun WelcomeScreen(projectName: String, hasProject: Boolean, onStart: () -> Unit, onContinue: () -> Unit) {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when { hour < 5 -> "Hello, night owl"; hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; hour < 21 -> "Good evening"; else -> "Hello" }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val top = if (dark) Color(0xFF16254A) else Color(0xFFFFE9B8)
    val bottom = MaterialTheme.colorScheme.background

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom, bottom)))) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))
            Stagger(0) { SunScene() }
            Spacer(Modifier.height(14.dp))
            Stagger(2) {
                Text("$greeting 👋", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Stagger(3) {
                Text(
                    "Let's put solar on a roof", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 4.dp),
                )
            }
            Stagger(4) {
                Text(
                    "I'm SolarFrame. Show me where the site is and I'll help you go from a satellite picture to a checked design.",
                    style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
                )
            }
            Stagger(5) { StepCarousel() }
            Spacer(Modifier.weight(1f))
            Stagger(10) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                    PrimaryButton("Start a new site", onClick = onStart, icon = Icons.Rounded.RocketLaunch)
                    if (hasProject) SoftButton("Continue with “$projectName”", onClick = onContinue)
                }
            }
        }
    }
}

/** A sun that slowly turns, breathes, and bounces when tapped. */
@Composable
private fun Sun() {
    val t = rememberInfiniteTransition(label = "sun")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(40_000, easing = LinearEasing)), label = "spin")
    val breathe by t.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "breathe")
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.size(150.dp).scale(breathe * pop.value).bounceClick {
            scope.launch { pop.animateTo(1.18f, tween(120)); pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center; val r = size.minDimension / 2f
            drawCircle(Brush.radialGradient(listOf(Palette.Sun.copy(alpha = 0.45f), Color.Transparent), c, r), r, c)
            for (k in 0 until 16) {
                val a = Math.toRadians((spin + k * 22.5).toDouble())
                val long = k % 2 == 0
                val r0 = r * 0.52f; val r1 = r * (if (long) 0.92f else 0.76f)
                drawLine(
                    Palette.Sun, c + Offset((cos(a) * r0).toFloat(), (sin(a) * r0).toFloat()),
                    c + Offset((cos(a) * r1).toFloat(), (sin(a) * r1).toFloat()), strokeWidth = if (long) 7f else 5f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
            drawCircle(Brush.linearGradient(listOf(Palette.Sun, Palette.SunDeep)), r * 0.46f, c)
        }
    }
}

@Composable
private fun StepRow(n: Int, s: Step) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(Palette.Sun.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(s.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text("$n  ${s.title}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(s.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


/**
 * A little roof under a sky you can drag: the sun, the sky colour, the glint on the panels and the shadow on the ground all follow
 * your finger from sunrise to sunset.
 */
@Composable
private fun SunScene() {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val time = remember { Animatable(0.12f) }
    val scope = rememberCoroutineScope()
    var touched by remember { mutableStateOf(false) }
    val drift = rememberInfiniteTransition(label = "clouds")
    val cloud by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "cloud")
    val pulse by drift.animateFloat(0.7f, 1f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "glow")
    LaunchedEffect(Unit) { time.animateTo(0.5f, tween(2600, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    val t = time.value
    val elev = sin(PI * t).toFloat().coerceAtLeast(0f)                // 0 at the horizon, 1 at noon
    val hours = 5.5 + t * 13.0
    val label = "%d:%02d  ·  sun %d° high".format(hours.toInt(), ((hours % 1) * 60).toInt(), (elev * 90).toInt())

    Box(
        Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(30.dp)).pointerInput(Unit) {
            detectDragGestures(onDragStart = { touched = true }) { change, _ ->
                change.consume(); scope.launch { time.snapTo(((change.position.x / size.width - 0.06f) / 0.88f).coerceIn(0f, 1f)) }
            }
        }.pointerInput(Unit) {
            detectTapGestures { o -> touched = true; scope.launch { time.animateTo(((o.x / size.width - 0.06f) / 0.88f).coerceIn(0f, 1f), tween(450)) } }
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val horizon = h * 0.74f
            // sky: dawn and dusk are warm and low, midday is blue
            val night = if (dark) Color(0xFF0E1B3D) else Color(0xFF7E9BD6)
            val topSky = lerp(lerp(night, Color(0xFF5B6CC8), (elev * 3f).coerceAtMost(1f)), if (dark) Color(0xFF2D6BD6) else Color(0xFF59AEFF), elev)
            val lowSky = lerp(Color(0xFFFF9B62), if (dark) Color(0xFF8CC4FF) else Color(0xFFD4EBFF), elev.coerceAtLeast(0.15f))
            drawRect(Brush.verticalGradient(listOf(topSky, lowSky), 0f, horizon), size = Size(w, horizon))
            // sun on its arc
            val sx = w * (0.06f + 0.88f * t); val sy = horizon - sin(PI * t).toFloat() * h * 0.60f - 6f
            drawCircle(Brush.radialGradient(listOf(Palette.Sun.copy(alpha = 0.55f * pulse), Color.Transparent), Offset(sx, sy), h * 0.38f), h * 0.38f, Offset(sx, sy))
            drawCircle(Brush.linearGradient(listOf(Color(0xFFFFE08A), Palette.SunDeep), Offset(sx - 30f, sy - 30f), Offset(sx + 30f, sy + 30f)), 26f, Offset(sx, sy))
            // clouds drifting
            for (k in 0 until 3) {
                val cx = ((cloud + k / 3f) % 1f) * (w + 160f) - 80f; val cy = h * (0.16f + 0.1f * k)
                val a = 0.55f * (0.4f + 0.6f * elev)
                drawOval(Color.White.copy(alpha = a), Offset(cx - 46f, cy - 11f), Size(92f, 24f)); drawOval(Color.White.copy(alpha = a), Offset(cx - 24f, cy - 21f), Size(54f, 28f))
            }
            // far hills and the ground
            val hills = Path().apply {
                moveTo(0f, horizon); for (i in 0..24) { val x = w * i / 24f; lineTo(x, horizon - 14f - 12f * sin(i * 0.9f) - 8f * cos(i * 0.4f)) }; lineTo(w, horizon); close()
            }
            drawPath(hills, lerp(Color(0xFF1D3B4A), Color(0xFF5E9C8A), elev))
            drawRect(Brush.verticalGradient(listOf(lerp(Color(0xFF16261F), Color(0xFF4F8A55), elev), lerp(Color(0xFF0E1914), Color(0xFF3C6E43), elev)), horizon, h), Offset(0f, horizon), Size(w, h - horizon))

            // the building (front, side and the panel roof), drawn in simple oblique view
            val bw = w * 0.30f; val bh = h * 0.28f; val x0 = w * 0.34f; val gy = horizon + 24f
            val dx = w * 0.10f; val dy = -h * 0.07f; val top = gy - bh
            // shadow, thrown away from the sun and longer when the sun is low
            val len = (bh * 1.6f / (0.25f + elev * 1.4f)).coerceAtMost(w * 0.5f)
            val dir = if (t < 0.5f) 1f else -1f
            val xa = if (dir > 0) x0 + bw + dx else x0
            val shadow = Path().apply {
                moveTo(xa, gy + dy); lineTo(xa + dir * len, gy + dy + 16f); lineTo(xa + dir * len, gy + 30f); lineTo(xa, gy + 10f); close()
            }
            drawPath(shadow, Color.Black.copy(alpha = 0.30f * (0.3f + elev)))
            val lit = 0.55f + 0.45f * elev
            drawRect(lerp(Color(0xFF3B4658), Color(0xFFE6D2B0), lit), Offset(x0, top), Size(bw, bh))
            val side = Path().apply { moveTo(x0 + bw, top); lineTo(x0 + bw + dx, top + dy); lineTo(x0 + bw + dx, gy + dy); lineTo(x0 + bw, gy); close() }
            drawPath(side, lerp(Color(0xFF2B3342), Color(0xFFC1AB88), lit))
            val roof = Path().apply { moveTo(x0, top); lineTo(x0 + bw, top); lineTo(x0 + bw + dx, top + dy); lineTo(x0 + dx, top + dy); close() }
            drawPath(roof, lerp(Color(0xFF445066), Color(0xFFB8BFCB), lit))
            // windows
            for (i in 0 until 3) for (j in 0 until 2) drawRoundRect(Color(0xFFBEE3FF).copy(alpha = 0.35f + 0.5f * (1f - elev) * 0.0f + 0.25f * elev), Offset(x0 + bw * (0.1f + 0.3f * i), top + bh * (0.15f + 0.4f * j)), Size(bw * 0.2f, bh * 0.24f), CornerRadius(4f))
            // panels on the roof
            for (i in 0 until 5) for (j in 0 until 2) {
                val u0 = 0.06f + 0.18f * i; val u1 = u0 + 0.15f; val v0 = 0.12f + 0.44f * j; val v1 = v0 + 0.36f
                fun p(u: Float, v: Float) = Offset(x0 + u * bw + v * dx, top + v * dy)
                val q = Path().apply { moveTo(p(u0, v0).x, p(u0, v0).y); lineTo(p(u1, v0).x, p(u1, v0).y); lineTo(p(u1, v1).x, p(u1, v1).y); lineTo(p(u0, v1).x, p(u0, v1).y); close() }
                val glint = (1f - kotlin.math.abs(t - (0.2f + 0.12f * i)) * 3f).coerceIn(0f, 1f) * elev
                drawPath(q, lerp(Color(0xFF1E3A8A), Color(0xFF3B82F6), 0.25f + 0.6f * elev + 0f).let { lerp(it, Color.White, glint * 0.7f) })
                drawPath(q, Color.White.copy(alpha = 0.55f), style = Stroke(1.5f))
            }
            // a few swaying plants
            for (k in 0 until 4) { val px = w * (0.08f + 0.07f * k); drawLine(Color(0xFF2F7D4B), Offset(px, h), Offset(px + 6f * sin(cloud * 40f + k), h - 26f - 6f * k), 4f, StrokeCap.Round) }
        }
        com.solarframe.app.ui.RoboCompass(Modifier.align(Alignment.TopEnd).padding(10.dp), 0f, (90f + 180f * t))
        Text(
            if (touched) label else "Drag across the sky to move the sun  ·  $label",
            style = MaterialTheme.typography.labelMedium, color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.38f)).padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

private val STEP_COLORS = listOf(Palette.Sky, Palette.Teal, Palette.Sun, Palette.SunDeep, Color(0xFFA78BFA), Palette.Good)

/** The journey as big swipeable cards. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun StepCarousel() {
    val state = rememberLazyListState()
    val cur by remember { derivedStateOf { state.firstVisibleItemIndex } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyRow(state = state, flingBehavior = rememberSnapFlingBehavior(state), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(STEPS) { i, s ->
                val c = STEP_COLORS[i % STEP_COLORS.size]
                Column(
                    Modifier.width(250.dp).clip(RoundedCornerShape(26.dp))
                        .background(Brush.linearGradient(listOf(c.copy(alpha = 0.32f), MaterialTheme.colorScheme.surfaceVariant)))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(c.copy(alpha = 0.30f)), contentAlignment = Alignment.Center) {
                            Icon(s.icon, null, tint = c, modifier = Modifier.size(26.dp))
                        }
                        Text("${i + 1}", style = MaterialTheme.typography.headlineMedium, color = c)
                    }
                    Text(s.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(s.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            STEPS.indices.forEach { i ->
                val on = i == cur
                val wd by androidx.compose.animation.core.animateDpAsState(if (on) 22.dp else 7.dp, tween(250), label = "dot")
                Box(Modifier.padding(horizontal = 3.dp).height(7.dp).width(wd).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline))
            }
        }
    }
}
