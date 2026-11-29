package com.solarframe.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.solarframe.app.data.ShadingResult
import com.solarframe.app.ui.AppViewModel
import com.solarframe.app.ui.Banner
import com.solarframe.app.ui.CardTitle
import com.solarframe.app.ui.Kind
import com.solarframe.app.ui.Load
import com.solarframe.app.ui.PrimaryButton
import com.solarframe.app.ui.ScreenTitle
import com.solarframe.app.ui.SoftCard
import com.solarframe.app.ui.Stagger
import com.solarframe.app.ui.UtilBar
import com.solarframe.app.ui.theme.Palette
import java.util.Locale

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

@Composable
fun ShadingScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val state = vm.shading
    LazyColumn(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Stagger(0) { ScreenTitle("Shading", "How much energy near objects and the rows themselves take away, through the year.") } }
        when (state) {
            is Load.Idle -> item {
                Stagger(1) {
                    SoftCard {
                        CardTitle("Near-shading study", "Casts the sun's rays across every module for the 21st of each month, 7:00 to 17:00.")
                        PrimaryButton("Run the shading study", { vm.runShading() }, icon = Icons.Rounded.WbSunny)
                    }
                }
            }
            is Load.Busy -> item { BusyCard("Tracing sunlight", listOf("Positioning the sun for each month…", "Casting rays across every module…", "Adding up the lost energy…")) }
            is Load.Failed -> item { Stagger(1) { FailedCard(state.message, state.offline) { vm.runShading() } } }
            is Load.Done -> {
                val r = state.value
                if (vm.shadingIsStale) item { Banner("The project changed after this study. Run it again to refresh.", Kind.Warn) }
                if (r.state != "ok") {
                    item { Stagger(1) { SoftCard { CardTitle("Needs a little more"); r.missing.ifEmpty { listOf("The study could not run.") }.forEach { Banner(it, Kind.Warn) } } } }
                } else {
                    item { Stagger(1) { GaugeCard(r) } }
                    item { Stagger(2) { PvsystCard(r, vm) } }
                    item { Stagger(2) { MonthsCard(r) } }
                    item { Stagger(3) { HeatmapCard(r) } }
                    item {
                        Stagger(4) {
                            SoftCard {
                                CardTitle("By table")
                                r.tables.forEach { UtilBar(it.name, (it.lossPct / 10.0).coerceIn(0.0, 1.0), detail = String.format(Locale.US, "%.2f %%", it.lossPct)) }
                            }
                        }
                    }
                }
                item { PrimaryButton("Run the study again", { vm.runShading() }, icon = Icons.Rounded.Refresh, modifier = Modifier.padding(bottom = 8.dp)) }
            }
        }
    }
}

@Composable
private fun GaugeCard(r: ShadingResult) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(r.totalLossPct) { sweep.snapTo(0f); sweep.animateTo((r.totalLossPct / 10.0).coerceIn(0.0, 1.0).toFloat(), tween(1300, easing = FastOutSlowInEasing)) }
    val color = when { r.totalLossPct < 2 -> Palette.Good; r.totalLossPct < 5 -> Palette.Warn; else -> Palette.Bad }
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    SoftCard {
        CardTitle("Energy lost to near shading", "Over the year, across ${r.modules} modules. The ring is full at 10 %.")
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(190.dp)) {
                val stroke = Stroke(width = 22f, cap = StrokeCap.Round)
                val inset = 14f
                val topLeft = Offset(inset, inset)
                val box = Size(size.width - 2 * inset, size.height - 2 * inset)
                drawArc(track, 135f, 270f, false, topLeft, box, style = stroke)
                drawArc(color, 135f, 270f * sweep.value, false, topLeft, box, style = stroke)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(String.format(Locale.US, "%.2f%%", r.totalLossPct), style = MaterialTheme.typography.headlineMedium, color = color)
                Text(if (r.totalLossPct < 2) "negligible" else if (r.totalLossPct < 5) "moderate" else "significant", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MonthsCard(r: ShadingResult) {
    val avg = List(12) { m -> r.tables.map { it.monthLossPct.getOrElse(m) { 0.0 } }.average().let { if (it.isNaN()) 0.0 else it } }
    val top = (avg.maxOrNull() ?: 0.0).coerceAtLeast(0.5)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(r) { grow.snapTo(0f); grow.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) }
    val bar = MaterialTheme.colorScheme.primary
    SoftCard {
        CardTitle("Month by month", "Average loss across tables. Winter sun is low, so shadows are longest in December.")
        Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
            avg.forEachIndexed { i, v ->
                Column(Modifier.weight(1f).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Box(
                        Modifier.fillMaxWidth().height((100.dp * (v / top).toFloat() * grow.value).coerceAtLeast(3.dp))
                            .clip(RoundedCornerShape(6.dp)).background(if (v > 0.0) bar else bar.copy(alpha = 0.25f)),
                    )
                    Text(MONTHS[i].take(1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun HeatmapCard(r: ShadingResult) {
    if (r.heatmap.isEmpty()) return
    val hours = r.hours
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(r) { reveal.snapTo(0f); reveal.animateTo(1f, tween(1200, easing = FastOutSlowInEasing)) }
    val empty = MaterialTheme.colorScheme.surfaceContainerHigh
    SoftCard {
        CardTitle("When the shade falls", "Share of modules in shadow, by month (rows) and hour of the day (columns).")
        Canvas(Modifier.fillMaxWidth().aspectRatio(hours.size.coerceAtLeast(1) / 12f * 1.6f + 0.001f)) {
            val cols = hours.size.coerceAtLeast(1)
            val cw = size.width / cols; val ch = size.height / 12f
            r.heatmap.forEachIndexed { m, row ->
                row.forEachIndexed { h, v ->
                    val a = (v.toFloat() * 1.6f).coerceIn(0f, 1f) * reveal.value
                    val base = if (v <= 0.0) empty else Color(0xFFFF7A18).copy(alpha = 0.25f + 0.75f * a)
                    drawRect(base, Offset(h * cw + 1.5f, m * ch + 1.5f), Size(cw - 3f, ch - 3f))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${(hours.firstOrNull() ?: 7.0).toInt()}:00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Jan at the top, Dec at the bottom", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${(hours.lastOrNull() ?: 17.0).toInt()}:00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PvsystCard(r: ShadingResult, vm: AppViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val id = (vm.design as? Load.Done)?.value?.designId
    val safe = com.solarframe.app.data.ShareFile.safeName(vm.project.name)
    SoftCard {
        CardTitle("Loss breakdown, PVsyst style", "The same chain PVsyst follows: beam shading, then the bypass-diode effect, then the sky light that is blocked.")
        @Composable fun row(label: String, v: Double) = UtilBar(label, (v / 10.0).coerceIn(0.0, 1.0), detail = String.format(Locale.US, "%.2f %%", v))
        row("Beam shading (linear)", r.totalLossPct)
        row("With bypass diodes (electrical)", r.electricalLossPct)
        row("Diffuse sky light blocked", r.diffuseLossPct)
        row("Total, beam + diffuse", r.totalWithDiffusePct)
        row("Total, electrical + diffuse", r.electricalWithDiffusePct)
        Text(
            "Method: ${r.gridPerModule}×${r.gridPerModule} points per module, ${(r.stepHours * 60).toInt()}-minute steps, diffuse share ${(r.diffuseFraction * 100).toInt()} %, 3 bypass sub-strings per module.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (id != null) {
            Text("Give PVsyst the 3D scene and the shading factor table to compare against its own result.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            com.solarframe.app.ui.SoftButton("PVsyst 3D scene (.dae)", { vm.exportFile(ctx, "/v1/designs/$id/scene.dae", "${safe}_PVsyst_scene.dae", "model/vnd.collada+xml", "PVsyst scene") }, enabled = vm.exporting == null)
            com.solarframe.app.ui.SoftButton("Shading factor table (.csv)", { vm.exportFile(ctx, "/v1/designs/$id/shading-factors.csv", "${safe}_shading_factors.csv", "text/csv", "Shading table") }, enabled = vm.exporting == null)
            com.solarframe.app.ui.SoftButton("Hourly shading (.csv)", { vm.exportFile(ctx, "/v1/designs/$id/shading-hourly.csv", "${safe}_shading_hourly.csv", "text/csv", "Hourly shading") }, enabled = vm.exporting == null)
            vm.exportProblem?.let { Banner(it, Kind.Bad) }
        }
    }
}
