package com.solarframe.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.solarframe.app.data.BlockResult
import com.solarframe.app.data.DesignResult
import com.solarframe.app.data.WindResult
import com.solarframe.app.ui.AppViewModel
import com.solarframe.app.ui.Banner
import com.solarframe.app.ui.CardTitle
import com.solarframe.app.ui.GradientCard
import com.solarframe.app.ui.Kind
import com.solarframe.app.ui.KeyValue
import com.solarframe.app.ui.Load
import com.solarframe.app.ui.PrimaryButton
import com.solarframe.app.ui.ScreenTitle
import com.solarframe.app.ui.SoftButton
import com.solarframe.app.ui.SoftCard
import com.solarframe.app.ui.StatTile
import com.solarframe.app.ui.Stagger
import com.solarframe.app.ui.UtilBar
import com.solarframe.app.ui.bounceClick
import com.solarframe.app.ui.theme.Palette
import kotlinx.coroutines.delay

/** Opens the Android share sheet with some text (a BOM csv or a STAAD file). */
fun shareText(context: Context, title: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, title))
}

@Composable
fun DesignScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val state = vm.design
    LazyColumn(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Stagger(0) { ScreenTitle("Design", "Wind loads, sections, frame analysis and fabrication weight in one run.") } }
        when (state) {
            is Load.Idle -> item { Stagger(1) { IdleCard(vm) } }
            is Load.Busy -> item { BusyCard("Designing", listOf(
                "Placing modules on your roof…", "Working out wind pressure…", "Sizing purlins and rafters…",
                "Analysing the 3D frames…", "Checking anchor bolts…", "Counting steel for the BOM…")) }
            is Load.Failed -> item { Stagger(1) { FailedCard(state.message, state.offline) { vm.runDesign() } } }
            is Load.Done -> {
                val r = state.value
                if (vm.designIsStale) item { Banner("The project changed after this result. Run again to bring it up to date.", Kind.Warn) }
                if (!r.usable) {
                    item { Stagger(1) { MissingCard(r) } }
                    item { PrimaryButton("Run again", { vm.runDesign() }, icon = Icons.Rounded.Refresh) }
                } else {
                    item { Stagger(1) { Hero(r) } }
                    item { Stagger(2) { Stats(r) } }
                    item { Stagger(3) { SectionsCard(r) } }
                    r.wind?.let { w -> item { Stagger(4) { WindCard(w) } } }
                    item { Stagger(5) { BlocksCard(vm, r) } }
                    if (r.notes.isNotEmpty() || r.surveyWarnings.isNotEmpty()) item {
                        Stagger(6) {
                            SoftCard {
                                CardTitle("Notes and assumptions")
                                (r.surveyWarnings + r.notes).forEach { Banner(it, Kind.Info) }
                            }
                        }
                    }
                    item { Stagger(7) { Banner(r.disclaimer, Kind.Warn) } }
                    item { PrimaryButton("Run the design again", { vm.runDesign() }, icon = Icons.Rounded.Refresh, modifier = Modifier.padding(bottom = 8.dp)) }
                }
            }
        }
    }
}

@Composable
private fun IdleCard(vm: AppViewModel) {
    val p = vm.project
    GradientCard(Palette.nightGradient) {
        Text("Ready when you are", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Text(
            "SolarFrame will lay modules out on ${p.parts.size} roof area(s), estimate wind loads for ${p.lat}°N ${p.lon}°E, " +
                "pick the lightest steel sections that pass, analyse every table frame and count the steel.",
            style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f),
        )
        Text("It takes 10 to 30 seconds on the server.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
        PrimaryButton("Run the design", { vm.runDesign() }, icon = Icons.Rounded.Engineering, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Shown while the server works: a rolling message and a gentle indeterminate bar so the wait feels like progress. */
@Composable
fun BusyCard(title: String, messages: List<String>) {
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2200); i = (i + 1) % messages.size } }
    SoftCard {
        CardTitle(title)
        Crossfade(targetState = i, animationSpec = tween(450), label = "busy-msg") { k ->
            Text(messages[k], style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
        Text("You can keep browsing other tabs; the result will be here when you come back.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun FailedCard(message: String, offline: Boolean, onRetry: () -> Unit) {
    SoftCard {
        Banner(message, Kind.Bad)
        if (offline) Text(
            "On the Android emulator the address is http://10.0.2.2:8080. On a phone use your computer's address, for example http://192.168.1.20:8080, and start the server with --host 0.0.0.0.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PrimaryButton("Try again", onRetry, icon = Icons.Rounded.Refresh)
    }
}

@Composable
private fun MissingCard(r: DesignResult) {
    SoftCard {
        CardTitle("Needs a little more", "Add these and run again:")
        (r.missing.ifEmpty { listOf("Something in the project could not be used.") }).forEach { Banner(it, Kind.Warn) }
    }
}

@Composable
private fun Hero(r: DesignResult) {
    val pass = r.passed
    GradientCard(if (pass) Palette.goodGradient else Palette.badGradient) {
        Text(if (pass) "PRELIMINARY PASS" else "CHECKS FAIL", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
        Text(
            if (pass) "The frames carry the loads." else "The heaviest sections tried still fail.",
            style = MaterialTheme.typography.headlineSmall, color = Color.White,
        )
        Text(
            if (pass) "Smallest passing step: ${(r.sections?.level ?: 0) + 1} of ${r.sections?.levels ?: 0}. An engineer must still verify it."
            else r.wind?.fails?.firstOrNull() ?: r.blocks.firstOrNull { !it.passed }?.fails?.firstOrNull() ?: "See the blocks below.",
            style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f),
        )
    }
}

@Composable
private fun Stats(r: DesignResult) {
    val s = r.summary ?: return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Modules", s.modules.toDouble(), "nos", 0, Palette.Sky, Modifier.weight(1f))
            StatTile("Capacity", s.kwp, "kWp", 2, Palette.Sun, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Tilt", s.tiltDeg, "°", 0, Palette.Teal, Modifier.weight(1f))
            StatTile("Steel", r.bom?.totalKg ?: 0.0, "kg", 0, Palette.Good, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SectionsCard(r: DesignResult) {
    val s = r.sections ?: return
    SoftCard {
        CardTitle("Chosen sections", "The lightest step of the ladder whose checks pass (steel fy ${s.fy.toInt()} MPa).")
        KeyValue("Purlin", s.purlin + " mm")
        KeyValue("Rafter", s.rafter + " mm")
        KeyValue("Column", s.column + " mm")
        KeyValue("Brace", s.brace + " mm")
        KeyValue("Anchor bolts", s.bolt)
    }
}

@Composable
private fun WindCard(w: WindResult) {
    SoftCard {
        CardTitle("Wind (IS 875 Part 3)", "Design wind speed ${"%.1f".format(w.designSpeed)} m/s, design pressure ${"%.2f".format(w.designPressureKnM2)} kN/m².")
        KeyValue("Uplift on modules", "${"%.2f".format(w.upliftKnM2)} kN/m²")
        KeyValue("Downward", "${"%.2f".format(w.downKnM2)} kN/m²")
        KeyValue("Along the slope", "${"%.2f".format(w.alongKnM2)} kN/m²")
        w.members.forEach { m ->
            UtilBar("${m.name} bending", m.bending)
            UtilBar("${m.name} shear", m.shear)
            UtilBar("${m.name} deflection", if (m.deflLimitMm > 0) m.deflMm / m.deflLimitMm else 0.0, detail = "${"%.1f".format(m.deflMm)} of ${"%.1f".format(m.deflLimitMm)} mm")
        }
        UtilBar("Anchor bolts", w.anchorUtil)
        KeyValue("Uplift per column", "${"%.1f".format(w.upliftPerColumnKn)} kN")
        w.fails.forEach { Banner(it, Kind.Bad) }
    }
}

@Composable
private fun BlocksCard(vm: AppViewModel, r: DesignResult) {
    SoftCard {
        CardTitle("Frame analysis", "Each table is solved as a 3D frame with second-order (P-delta) effects.")
        r.blocks.forEachIndexed { i, b -> BlockRow(vm, r, i, b) }
    }
}

@Composable
private fun BlockRow(vm: AppViewModel, r: DesignResult, index: Int, b: BlockResult) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().animateContentSize(tween(320)),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${b.name}  ·  ${b.rows} × ${b.perRow}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(if (b.passed) "PASS" else "FAIL", style = MaterialTheme.typography.labelLarge, color = if (b.passed) Palette.Good else Palette.Bad)
        }
        if (b.error != null) Banner(b.error, Kind.Bad) else {
            UtilBar("Worst member", b.memberUtil)
            UtilBar("Sway", b.swayUtil, detail = "${"%.1f".format(b.swayMm)} of ${"%.1f".format(b.swayLimitMm)} mm")
            AnimatedVisibility(open) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    KeyValue("Largest movement", "${"%.1f".format(b.displacementMm)} mm")
                    KeyValue("Model size", "${b.nodes} nodes, ${b.members} members")
                    b.fails.forEach { Banner(it, Kind.Bad) }
                    if (r.designId != null) SoftButton("Share STAAD file", onClick = {
                        vm.export("/v1/designs/${r.designId}/staad.std?block=$index",
                            onText = { shareText(context, "${b.name} STAAD", it) }, onError = { })
                    }, icon = Icons.Rounded.Download)
                }
            }
            Text(
                if (open) "Show less" else "Show details", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.bounceClick { open = !open }.padding(vertical = 6.dp),
            )
        }
    }
}
