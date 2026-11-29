package com.solarframe.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.solarframe.app.data.ALL_CHECK_IDS
import com.solarframe.app.data.CHECKLIST
import com.solarframe.app.data.ShareFile
import com.solarframe.app.ui.AppViewModel
import com.solarframe.app.ui.Banner
import com.solarframe.app.ui.CardTitle
import com.solarframe.app.ui.Kind
import com.solarframe.app.ui.Load
import com.solarframe.app.ui.PrimaryButton
import com.solarframe.app.ui.ScreenTitle
import com.solarframe.app.ui.SoftButton
import com.solarframe.app.ui.SoftCard
import com.solarframe.app.ui.Stagger
import com.solarframe.app.ui.bounceClick
import com.solarframe.app.ui.theme.Palette
import kotlin.math.cos
import java.util.Locale

@Composable
fun FinishScreen(vm: AppViewModel, onBom: () -> Unit, onDesign: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val p = vm.project
    val r = (vm.design as? Load.Done)?.value?.takeIf { it.usable }
    val id = r?.designId
    val done = vm.checks.count { it in ALL_CHECK_IDS }
    val walkways = p.obstacles.filter { it.isWalkway }

    LazyColumn(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Stagger(0) { ScreenTitle("Finish", "Hand the design to AutoCAD and PVsyst, check the walkways, walk the inspection, then close the survey.") } }

        item {
            Stagger(1) {
                SoftCard {
                    CardTitle("Files for the designer", "Real files you can open in AutoCAD and PVsyst. Each one is shared from this phone.")
                    if (id == null) {
                        Banner("Run the design first. The files are made from the finished design.", Kind.Info)
                        SoftButton("Go to Design", onClick = onDesign)
                    } else {
                        val safe = ShareFile.safeName(p.name)
                        PrimaryButton(
                            if (vm.exporting == "AutoCAD plan") "Preparing…" else "AutoCAD plan (.dxf)",
                            onClick = { vm.exportFile(ctx, "/v1/designs/$id/plan.dxf", "${safe}_plan.dxf", "application/dxf", "AutoCAD plan") },
                            icon = Icons.Rounded.Share, loading = vm.exporting == "AutoCAD plan",
                        )
                        Text("Roof outline with dimensions, obstacles, modules and the steel frame on separate layers, in millimetres.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SoftButton(
                            "PVsyst 3D scene (.dae)",
                            onClick = { vm.exportFile(ctx, "/v1/designs/$id/scene.dae", "${safe}_PVsyst_scene.dae", "model/vnd.collada+xml", "PVsyst scene") },
                            icon = Icons.Rounded.Share, enabled = vm.exporting == null,
                        )
                        SoftButton("Bill of materials", onClick = onBom)
                    }
                    vm.exportProblem?.let { Banner(it, Kind.Bad) }
                }
            }
        }

        item {
            Stagger(2) {
                SoftCard {
                    CardTitle("Walkways and access", "Maintenance paths keep modules off the strip and cast no shadow.")
                    if (walkways.isEmpty()) {
                        Banner("No walkway drawn yet. On the Roof tab choose Draw walkway and drag a strip along the path.", Kind.Warn)
                    } else {
                        walkways.forEach { w ->
                            Text("${w.name}: %.1f × %.1f m".format(Locale.US, w.w, w.d), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                        val narrow = walkways.filter { minOf(it.w, it.d) < 0.6 }
                        if (narrow.isNotEmpty()) Banner("${narrow.joinToString { it.name }} narrower than 0.6 m. A usable path is at least 0.6 m wide.", Kind.Warn)
                        else Banner("${walkways.size} walkway(s), all at least 0.6 m wide.", Kind.Good)
                    }
                    r?.summary?.let { s ->
                        val aisle = s.pitchM - (modDepthAcross(p.moduleLengthMm, s.tiltDeg))
                        if (aisle > 0) {
                            Text("Gap between rows (single-row tables): %.2f m".format(Locale.US, aisle) + if (aisle >= 0.6) " (usable as an aisle)." else " (too tight to walk).",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        CHECKLIST.forEachIndexed { gi, g ->
            item {
                Stagger(3 + gi) {
                    SoftCard {
                        CardTitle(g.title, g.hint)
                        g.items.forEach { it ->
                            val on = it.id in vm.checks
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).bounceClick { vm.toggleCheck(it.id) }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (on) Palette.Good else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp))
                                Text(it.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        item {
            Stagger(7) {
                SoftCard {
                    CardTitle("Survey sign-off", "$done of ${ALL_CHECK_IDS.size} checks ticked.")
                    if (vm.completedAt != null) {
                        Banner("Survey completed ${vm.completedAt}.", Kind.Good)
                        SoftButton("Share the survey report", onClick = {
                            ShareFile.share(ctx, ShareFile.write(ctx, "${ShareFile.safeName(p.name)}_survey.txt", report(vm)), "text/plain", "Survey report")
                        }, icon = Icons.Rounded.Share)
                    } else {
                        PrimaryButton("Mark survey complete", onClick = { vm.markSurveyComplete() }, enabled = done == ALL_CHECK_IDS.size)
                        if (done < ALL_CHECK_IDS.size) Text("Tick every check above to finish the survey.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun modDepthAcross(lengthMm: Double, tiltDeg: Double): Double = lengthMm / 1000.0 * cos(Math.toRadians(tiltDeg))

private fun report(vm: AppViewModel): String {
    val p = vm.project
    val r = (vm.design as? Load.Done)?.value?.takeIf { it.usable }
    val sh = (vm.shading as? Load.Done)?.value?.takeIf { it.state == "ok" }
    return buildString {
        appendLine("SolarFrame survey report: ${p.name}")
        appendLine("Location: %.5f, %.5f".format(Locale.US, p.lat, p.lon))
        appendLine("Completed: ${vm.completedAt}")
        r?.summary?.let { appendLine("Design: ${it.modules} modules, %.2f kWp, tilt %.0f deg".format(Locale.US, it.kwp, it.tiltDeg)) }
        r?.structure?.let { appendLine("Steel: %.0f kg".format(Locale.US, it.totalKg)) }
        sh?.let { appendLine("Shading: beam %.2f %%, with bypass diodes %.2f %%, with diffuse %.2f %%".format(Locale.US, it.totalLossPct, it.electricalLossPct, it.electricalWithDiffusePct)) }
        appendLine("Walkways: ${p.obstacles.count { it.isWalkway }}")
        appendLine()
        CHECKLIST.forEach { g ->
            appendLine(g.title)
            g.items.forEach { appendLine("  [${if (it.id in vm.checks) "x" else " "}] ${it.text}") }
        }
        appendLine()
        appendLine("Estimates only. Final design needs engineer review and site verification.")
    }
}
