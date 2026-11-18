package com.solarframe.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.solarframe.app.data.BomTable
import com.solarframe.app.ui.AnimatedNumber
import com.solarframe.app.ui.AppViewModel
import com.solarframe.app.ui.Banner
import com.solarframe.app.ui.CardTitle
import com.solarframe.app.ui.GradientCard
import com.solarframe.app.ui.Kind
import com.solarframe.app.ui.Load
import com.solarframe.app.ui.PrimaryButton
import com.solarframe.app.ui.ScreenTitle
import com.solarframe.app.ui.SoftButton
import com.solarframe.app.ui.SoftCard
import com.solarframe.app.ui.Stagger
import com.solarframe.app.ui.bounceClick
import com.solarframe.app.ui.formatNumber
import com.solarframe.app.ui.theme.Palette

@Composable
fun BomScreen(vm: AppViewModel, onDesign: () -> Unit, modifier: Modifier = Modifier) {
    val done = (vm.design as? Load.Done)?.value
    val bom = done?.bom
    val context = LocalContext.current
    var exportError by remember { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Stagger(0) { ScreenTitle("Bill of materials", "Every cut piece of steel for fabrication, with weights.") } }
        if (done == null || bom == null || done.designId == null) {
            item {
                Stagger(1) {
                    SoftCard {
                        CardTitle("Nothing to list yet", "The BOM comes from a finished design.")
                        PrimaryButton("Go to Design", onDesign, icon = Icons.Rounded.Engineering)
                    }
                }
            }
        } else {
            if (vm.designIsStale) item { Banner("The project changed after this design. Run it again for an up-to-date BOM.", Kind.Warn) }
            item {
                Stagger(1) {
                    GradientCard(Palette.nightGradient) {
                        Text(bom.title, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                        Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AnimatedNumber(bom.totalKg, 0, color = Palette.Sun, style = MaterialTheme.typography.displaySmall)
                            Text("kg of steel", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        val kwp = done.summary?.kwp ?: 0.0
                        if (kwp > 0) Text("${formatNumber(bom.totalKg / kwp, 1)} kg per kWp  ·  ${bom.modules} modules", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                    }
                }
            }
            item {
                Stagger(2) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Share BOM as CSV", {
                            vm.export("/v1/designs/${done.designId}/bom.csv", onText = { shareText(context, bom.title, it) }, onError = { exportError = it })
                        }, icon = Icons.Rounded.Share)
                        exportError?.let { Banner(it, Kind.Bad) }
                    }
                }
            }
            itemsIndexed(bom.tables) { i, t -> Stagger(3 + i) { TableCard(t) } }
        }
    }
}

@Composable
private fun TableCard(t: BomTable) {
    var open by remember { mutableStateOf(false) }
    SoftCard(Modifier.animateContentSize(tween(320))) {
        Row(Modifier.fillMaxWidth().bounceClick { open = !open }, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(t.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(if (t.modules > 0) "${t.modules} modules  ·  ${t.rows.size} lines" else "${t.rows.size} lines", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${formatNumber(t.totalKg, 0)} kg", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        AnimatedVisibility(open) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (t.rows + listOfNotNull(t.plate)).forEach { r ->
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(r.desc, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            Text("${formatNumber(r.kg, 1)} kg", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text("${r.section}  ·  ${formatNumber(r.lengthMm, 0)} mm × ${r.qty}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
