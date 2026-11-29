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
import androidx.compose.foundation.background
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
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(28.dp))
            Stagger(0) { Sun() }
            Spacer(Modifier.height(18.dp))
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
            STEPS.forEachIndexed { i, s ->
                Stagger(5 + i) { StepRow(i + 1, s) }
                Spacer(Modifier.height(10.dp))
            }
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
