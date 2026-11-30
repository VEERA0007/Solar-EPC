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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.border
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

    Box(Modifier.fillMaxSize()) {
        com.solarframe.app.ui.BlueprintBackground()
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))
            Stagger(0) { TrussScene() }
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
            Stagger(5) { StepLadder() }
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
 * A roof truss that draws itself member by member over a drafting grid, then takes its solar panels. The sky behind it follows your
 * finger: drag to move the sun and the shadow, the sky colour and the glint on each slope follow.
 */
@Composable
private fun TrussScene() {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val time = remember { Animatable(0.12f) }
    val build = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var touched by remember { mutableStateOf(false) }
    val drift = rememberInfiniteTransition(label = "scene")
    val cloud by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "cloud")
    val pulse by drift.animateFloat(0.7f, 1f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "glow")
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    LaunchedEffect(Unit) {
        launch { time.animateTo(0.5f, tween(3200, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
        build.animateTo(1f, tween(3000, delayMillis = 300, easing = LinearEasing))
    }
    val t = time.value
    val elev = sin(PI * t).toFloat().coerceAtLeast(0f)
    val hours = 5.5 + t * 13.0
    val label = "%d:%02d  ·  sun %d° high".format(hours.toInt(), ((hours % 1) * 60).toInt(), (elev * 90).toInt())

    Box(
        Modifier.fillMaxWidth().height(270.dp).clip(com.solarframe.app.ui.PlateShape)
            .border(1.5.dp, Brush.linearGradient(listOf(com.solarframe.app.ui.SteelLight.copy(alpha = 0.6f), com.solarframe.app.ui.SteelDark)), com.solarframe.app.ui.PlateShape)
            .pointerInput(Unit) {
                detectDragGestures(onDragStart = { touched = true }) { change, _ ->
                    change.consume(); scope.launch { time.snapTo(((change.position.x / size.width - 0.06f) / 0.88f).coerceIn(0f, 1f)) }
                }
            }.pointerInput(Unit) {
                detectTapGestures { o -> touched = true; scope.launch { time.animateTo(((o.x / size.width - 0.06f) / 0.88f).coerceIn(0f, 1f), tween(450)) } }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val horizon = h * 0.80f
            val night = if (dark) Color(0xFF0B1730) else Color(0xFF6F8FD0)
            val topSky = lerp(lerp(night, Color(0xFF3F55A8), (elev * 3f).coerceAtMost(1f)), if (dark) Color(0xFF1E5CC4) else Color(0xFF4FA3FF), elev)
            val lowSky = lerp(Color(0xFFE0814F), if (dark) Color(0xFF5B9BDB) else Color(0xFFC4E2FF), elev.coerceAtLeast(0.15f))
            drawRect(Brush.verticalGradient(listOf(topSky, lowSky), 0f, horizon), size = Size(w, horizon))
            // the drawing grid over the sky
            val g = 22.dp.toPx(); var gx = 0f
            while (gx < w) { drawLine(Color.White.copy(alpha = 0.07f), Offset(gx, 0f), Offset(gx, h), 1f); gx += g }
            var gy2 = 0f
            while (gy2 < h) { drawLine(Color.White.copy(alpha = 0.07f), Offset(0f, gy2), Offset(w, gy2), 1f); gy2 += g }
            // sun
            val sx = w * (0.06f + 0.88f * t); val sy = horizon - sin(PI * t).toFloat() * h * 0.66f - 6f
            drawCircle(Brush.radialGradient(listOf(Palette.Sun.copy(alpha = 0.55f * pulse), Color.Transparent), Offset(sx, sy), h * 0.40f), h * 0.40f, Offset(sx, sy))
            drawCircle(Brush.linearGradient(listOf(Color(0xFFFFE08A), Palette.SunDeep), Offset(sx - 30f, sy - 30f), Offset(sx + 30f, sy + 30f)), 24f, Offset(sx, sy))
            for (k in 0 until 2) {
                val cx = ((cloud + k / 2f) % 1f) * (w + 160f) - 80f; val cy = h * (0.13f + 0.09f * k)
                val a = 0.5f * (0.4f + 0.6f * elev)
                drawOval(Color.White.copy(alpha = a), Offset(cx - 44f, cy - 10f), Size(88f, 22f)); drawOval(Color.White.copy(alpha = a), Offset(cx - 22f, cy - 19f), Size(50f, 26f))
            }
            // ground slab with drafting hatch
            drawRect(Brush.verticalGradient(listOf(Color(0xFF223046), Color(0xFF111A2A)), horizon, h), Offset(0f, horizon), Size(w, h - horizon))
            drawLine(com.solarframe.app.ui.SteelLight, Offset(0f, horizon), Offset(w, horizon), 3f)
            var hx = -h; while (hx < w) { drawLine(Color.White.copy(alpha = 0.10f), Offset(hx, h), Offset(hx + (h - horizon), horizon), 1.5f); hx += 14.dp.toPx() }

            // the truss
            val x0 = w * 0.20f; val x1 = w * 0.80f; val xm = w * 0.5f
            val eave = horizon - h * 0.17f; val apexY = horizon - h * 0.50f
            val e0 = Offset(x0, eave); val e1 = Offset(x1, eave); val apex = Offset(xm, apexY)
            val tie = Offset(xm, eave)
            val m0 = Offset((x0 + xm) / 2, (eave + apexY) / 2); val m1 = Offset((x1 + xm) / 2, (eave + apexY) / 2)
            // shadow thrown on the ground, longer when the sun is low
            if (elev > 0.04f) {
                val dir = if (t < 0.5f) 1f else -1f
                fun shx(p: Offset) = p.x + dir * ((horizon - p.y) / kotlin.math.tan((0.12 + elev * 1.35)).toFloat()).coerceAtMost(w * 0.5f)
                val sh = Path().apply { moveTo(x0, horizon); lineTo(shx(e0), horizon + 10f); lineTo(shx(apex), horizon + 20f); lineTo(shx(e1), horizon + 10f); lineTo(x1, horizon); close() }
                drawPath(sh, Color.Black.copy(alpha = 0.32f * (0.35f + elev)))
            }
            val members = listOf(
                Triple(Offset(x0, horizon), e0, 7f), Triple(Offset(x1, horizon), e1, 7f), Triple(e0, e1, 5f), Triple(e0, apex, 7f), Triple(apex, e1, 7f),
                Triple(apex, tie, 5f), Triple(tie, m0, 4f), Triple(tie, m1, 4f),
            )
            val n = members.size
            members.forEachIndexed { i, (a, b, wd) ->
                val f = (build.value * n - i).coerceIn(0f, 1f)
                if (f > 0f) {
                    val end = a + (b - a) * f
                    drawLine(Color.Black.copy(alpha = 0.35f), a + Offset(2f, 3f), end + Offset(2f, 3f), wd, StrokeCap.Round)
                    drawLine(Brush.linearGradient(listOf(com.solarframe.app.ui.SteelLight, com.solarframe.app.ui.SteelMid), a, end), a, end, wd, StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = 0.5f), a - Offset(1f, 1f), end - Offset(1f, 1f), wd * 0.2f, StrokeCap.Round)
                }
            }
            // base plates and joint bolts
            for (p in listOf(Offset(x0, horizon), Offset(x1, horizon))) drawRect(com.solarframe.app.ui.SteelMid, p - Offset(14f, 0f), Size(28f, 5f))
            if (build.value > 0.6f) for (p in listOf(e0, e1, apex, tie, m0, m1)) com.solarframe.app.ui.boltHeadAt(this, p, 4f)
            // purlins across the rafters
            val ap = ((build.value - 0.7f) / 0.3f).coerceIn(0f, 1f)
            if (ap > 0f) for (k in 1..3) for ((a, b) in listOf(e0 to apex, e1 to apex)) {
                val p = a + (b - a) * (k / 4f); val nx = if (a.x < xm) -1f else 1f
                drawLine(com.solarframe.app.ui.SteelDark, p, p + Offset(nx * 9f * ap, -9f * ap), 3f, StrokeCap.Round)
            }
            // panels on both slopes; the slope that faces the sun lights up
            if (ap > 0f) for ((a, b) in listOf(e0 to apex, e1 to apex)) {
                val dx = b.x - a.x; val dy = b.y - a.y; val len = kotlin.math.hypot(dx, dy)
                val ux = dx / len; val uy = dy / len
                var nx = uy; var ny = -ux; if (ny > 0) { nx = -nx; ny = -ny }       // outward, upward normal
                val vx = sx - (a.x + b.x) / 2; val vy = sy - (a.y + b.y) / 2; val vl = kotlin.math.hypot(vx, vy).coerceAtLeast(1f)
                val lit = ((nx * vx + ny * vy) / vl).coerceIn(0f, 1f) * elev
                val off = 12f
                for (k in 0 until 4) {
                    val s0 = 0.06f + 0.235f * k; val s1 = s0 + 0.2f
                    val p0 = a + (b - a) * s0 + Offset(nx * off, ny * off) * ap; val p1 = a + (b - a) * s1 + Offset(nx * off, ny * off) * ap
                    val q = Path().apply { moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(p1.x + nx * 9f, p1.y + ny * 9f); lineTo(p0.x + nx * 9f, p0.y + ny * 9f); close() }
                    drawPath(q, lerp(lerp(Color(0xFF1B2F78), Color(0xFF3F86F5), 0.3f + 0.6f * elev), Color.White, lit * 0.65f))
                    drawPath(q, Color.White.copy(alpha = 0.6f), style = Stroke(1.2f))
                }
            }
            // dimensions, drafted under the ground line
            val dim = com.solarframe.app.ui.SteelLight
            val yd = horizon + 22f
            drawLine(dim, Offset(x0, yd), Offset(x1, yd), 1.5f)
            for (xx in listOf(x0, x1)) { drawLine(dim, Offset(xx, horizon + 8f), Offset(xx, yd + 6f), 1.5f); drawLine(dim, Offset(xx - 6f, yd + 5f), Offset(xx + 6f, yd - 5f), 2f) }
            val lay = measurer.measure("SPAN 12.0 m", androidx.compose.ui.text.TextStyle(color = dim, fontSize = 10.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
            drawRect(Color(0xFF111A2A), Offset(xm - lay.size.width / 2f - 4f, yd - lay.size.height / 2f), Size(lay.size.width + 8f, lay.size.height.toFloat()))
            drawText(lay, topLeft = Offset(xm - lay.size.width / 2f, yd - lay.size.height / 2f))
        }
        com.solarframe.app.ui.RoboCompass(Modifier.align(Alignment.TopEnd).padding(12.dp), 0f, (90f + 180f * t))
        Text(
            if (touched) label else "Drag across the sky to move the sun  ·  $label",
            style = MaterialTheme.typography.labelSmall, color = Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp).clip(com.solarframe.app.ui.PlateSmall).background(Color.Black.copy(alpha = 0.40f)).padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

/** The journey as a ladder: two steel rails run down the page and every step sits on a rung that lights up as the ladder is climbed. */
@Composable
private fun StepLadder() {
    var lit by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(900); for (i in 1..STEPS.size) { lit = i; kotlinx.coroutines.delay(300) } }
    Column(Modifier.fillMaxWidth()) {
        STEPS.forEachIndexed { i, s ->
            val on = i < lit
            val rung by androidx.compose.animation.animateColorAsState(if (on) Palette.Sun else com.solarframe.app.ui.SteelDark, tween(300), label = "rung")
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                Box(Modifier.width(60.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val cy = size.height / 2f
                        for (x in listOf(size.width * 0.20f, size.width * 0.80f)) {
                            drawLine(Brush.horizontalGradient(listOf(com.solarframe.app.ui.SteelDark, com.solarframe.app.ui.SteelLight, com.solarframe.app.ui.SteelMid), x - 4f, x + 4f), Offset(x, 0f), Offset(x, size.height), 8f)
                        }
                        drawLine(rung, Offset(size.width * 0.20f, cy), Offset(size.width * 0.80f, cy), 9f, StrokeCap.Round)
                        if (on) drawLine(Color.White.copy(alpha = 0.55f), Offset(size.width * 0.22f, cy - 2f), Offset(size.width * 0.78f, cy - 2f), 2f, StrokeCap.Round)
                    }
                    Box(Modifier.size(30.dp).clip(CircleShape).background(if (on) Palette.Sun else MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = if (on) Palette.Ink else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(
                    Modifier.weight(1f).padding(vertical = 5.dp).clip(com.solarframe.app.ui.PlateSmall)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                        .border(1.dp, (if (on) Palette.Sun else com.solarframe.app.ui.SteelMid).copy(alpha = 0.55f), com.solarframe.app.ui.PlateSmall)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(s.icon, null, tint = if (on) Palette.Sun else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Text(s.title.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Text(s.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
