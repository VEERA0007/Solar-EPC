package com.solarframe.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.solarframe.app.data.MODULE_PRESETS
import com.solarframe.app.ui.AppViewModel
import com.solarframe.app.ui.Banner
import com.solarframe.app.ui.CardTitle
import com.solarframe.app.ui.ChipRow
import com.solarframe.app.ui.Kind
import com.solarframe.app.ui.NumberField
import com.solarframe.app.ui.PrimaryButton
import com.solarframe.app.ui.ScreenTitle
import com.solarframe.app.ui.Segmented
import com.solarframe.app.ui.SoftButton
import com.solarframe.app.ui.SoftCard
import com.solarframe.app.ui.Stagger
import com.solarframe.app.ui.TextInput

@Composable
fun ProjectScreen(vm: AppViewModel, onNext: () -> Unit, modifier: Modifier = Modifier) {
    val p = vm.project
    LazyColumn(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Stagger(0) { ScreenTitle("Project", "Where the roof is and what goes on it.") } }

        item {
            Stagger(1) {
                SoftCard {
                    CardTitle("Site", "Inside India. The wind speed and tilt are estimates until you confirm them.")
                    TextInput("Project name", p.name, { v -> vm.edit { it.copy(name = v) } })
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberField("Latitude", p.lat, { v -> vm.edit { it.copy(lat = v) } }, Modifier.weight(1f), "°N", 4)
                        NumberField("Longitude", p.lon, { v -> vm.edit { it.copy(lon = v) } }, Modifier.weight(1f), "°E", 4)
                    }
                    SoftButton(
                        if (vm.siteBusy) "Asking the server…" else "Estimate wind speed and tilt for this location",
                        onClick = { vm.estimateSite() }, icon = Icons.Rounded.MyLocation, enabled = !vm.siteBusy,
                    )
                    vm.siteNote?.let { Banner(it, Kind.Info) }
                    vm.siteError?.let { Banner(it, Kind.Bad) }
                }
            }
        }

        item {
            Stagger(2) {
                SoftCard {
                    CardTitle("Building", "Heights from the top of the roof slab.")
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberField("Height to roof", p.buildingHeightM, { v -> vm.edit { it.copy(buildingHeightM = v) } }, Modifier.weight(1f), "m")
                        NumberField("Parapet", p.parapetM, { v -> vm.edit { it.copy(parapetM = v) } }, Modifier.weight(1f), "m")
                    }
                    NumberField(
                        "Basic wind speed Vb (blank = estimate)", p.basicWindSpeed ?: 0.0,
                        { v -> vm.edit { it.copy(basicWindSpeed = if (v > 0) v else null) } }, suffix = "m/s",
                    )
                }
            }
        }

        item {
            Stagger(3) {
                SoftCard {
                    CardTitle("Solar module", "Pick a common size or type your own from the datasheet.")
                    val sel = MODULE_PRESETS.indexOfFirst {
                        it.lengthMm == p.moduleLengthMm && it.widthMm == p.moduleWidthMm && it.watt == p.moduleWatt
                    }
                    ChipRow(MODULE_PRESETS.map { it.label }, sel, { i ->
                        val m = MODULE_PRESETS[i]
                        vm.edit { it.copy(moduleLengthMm = m.lengthMm, moduleWidthMm = m.widthMm, moduleWatt = m.watt, moduleKg = m.kg) }
                    })
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberField("Length", p.moduleLengthMm, { v -> vm.edit { it.copy(moduleLengthMm = v) } }, Modifier.weight(1f), "mm")
                        NumberField("Width", p.moduleWidthMm, { v -> vm.edit { it.copy(moduleWidthMm = v) } }, Modifier.weight(1f), "mm")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberField("Rating", p.moduleWatt, { v -> vm.edit { it.copy(moduleWatt = v) } }, Modifier.weight(1f), "Wp")
                        NumberField("Weight", p.moduleKg, { v -> vm.edit { it.copy(moduleKg = v) } }, Modifier.weight(1f), "kg")
                    }
                    Segmented(listOf("Portrait", "Landscape"), if (p.portrait) 0 else 1, { i -> vm.edit { it.copy(portrait = i == 0) } })
                }
            }
        }

        item {
            Stagger(4) {
                SoftCard {
                    CardTitle("Array", "How the tables are laid out on the roof.")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("Tilt from latitude", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            Text("Let the server suggest the tilt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = p.tiltDeg == null,
                            onCheckedChange = { auto -> vm.edit { it.copy(tiltDeg = if (auto) null else 15.0) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
                        )
                    }
                    if (p.tiltDeg != null) {
                        NumberField("Tilt", p.tiltDeg, { v -> vm.edit { it.copy(tiltDeg = v) } }, suffix = "°")
                    }
                    Text("Rows of modules per table", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Segmented(listOf("1", "2", "3", "4"), (p.rows - 1).coerceIn(0, 3), { i -> vm.edit { it.copy(rows = i + 1) } })
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberField("Low edge height", p.lowEdgeMm, { v -> vm.edit { it.copy(lowEdgeMm = v) } }, Modifier.weight(1f), "mm", 0)
                        NumberField("Gap between rows", p.gapMm, { v -> vm.edit { it.copy(gapMm = v) } }, Modifier.weight(1f), "mm", 0)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberField("Edge setback", p.setbackM, { v -> vm.edit { it.copy(setbackM = v) } }, Modifier.weight(1f), "m")
                        NumberField("Walkway clearance", p.clearanceM, { v -> vm.edit { it.copy(clearanceM = v) } }, Modifier.weight(1f), "m")
                    }
                    NumberField("Sheet top points to (0 = north)", p.sheetTopDeg, { v -> vm.edit { it.copy(sheetTopDeg = v) } }, suffix = "°")
                }
            }
        }

        item {
            Stagger(5) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    PrimaryButton("Next: draw the roof", onClick = onNext, icon = Icons.Rounded.GridView)
                    SoftButton("Start a new project", onClick = { vm.newProject() })
                }
            }
        }
    }
}
