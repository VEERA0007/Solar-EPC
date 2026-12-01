package com.solarframe.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.solarframe.app.ui.screens.BomScreen
import com.solarframe.app.ui.screens.DesignScreen
import com.solarframe.app.ui.screens.ProjectScreen
import com.solarframe.app.ui.screens.RoofScreen
import com.solarframe.app.ui.screens.FinishScreen
import com.solarframe.app.ui.screens.SettingsDialog
import com.solarframe.app.ui.screens.SiteScreen
import com.solarframe.app.ui.screens.View3DScreen
import com.solarframe.app.ui.screens.WelcomeScreen
import com.solarframe.app.ui.screens.ShadingScreen
import com.solarframe.app.ui.theme.Palette

private enum class Tab(val label: String, val icon: ImageVector, val inBar: Boolean = true) {
    Site("Site", Icons.Rounded.MyLocation),
    Roof("Roof", Icons.Rounded.GridView),
    View3D("3D", Icons.Rounded.ViewInAr),
    Setup("Setup", Icons.Rounded.Folder),
    Design("Design", Icons.Rounded.Engineering),
    Shading("Shade", Icons.Rounded.WbSunny),
    Finish("Finish", Icons.Rounded.Inventory2),
    Bom("BOM", Icons.Rounded.Inventory2, false),
}

@Composable
fun SolarFrameApp(vm: AppViewModel = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var welcome by rememberSaveable { mutableStateOf(true) }

    Box(Modifier.fillMaxSize()) {
    BlueprintBackground()
    Surface(Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color.Transparent) {
      AnimatedContent(
        targetState = welcome,
        transitionSpec = { (fadeIn(tween(500)) + scaleIn(tween(500), initialScale = 0.96f)).togetherWith(fadeOut(tween(300))) },
        label = "welcome",
      ) { onWelcome ->
        if (onWelcome) {
            val started = vm.project.name != "New project" || vm.map != null || vm.project.parts.size != 1
            WelcomeScreen(
                vm.project.name, started,
                onStart = { vm.newProject(); tab = Tab.Site.ordinal; welcome = false },
                onContinue = { tab = if (vm.map != null) Tab.Roof.ordinal else Tab.Site.ordinal; welcome = false },
            )
        } else Row(Modifier.fillMaxSize()) {
            ToolRail(tab) { tab = it }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                StatusHud(vm, tab, onSettings = { showSettings = true })
                Box(Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            val dir = if (targetState > initialState) 1 else -1
                            (slideInVertically(tween(380, easing = FastOutSlowInEasing)) { dir * (it / 10) } + fadeIn(tween(300, delayMillis = 80)))
                                .togetherWith(slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { -dir * (it / 14) } + fadeOut(tween(140)))
                        },
                        label = "tabs",
                    ) { t ->
                        when (Tab.entries[t]) {
                            Tab.Site -> SiteScreen(vm, onRoof = { tab = Tab.Roof.ordinal })
                            Tab.View3D -> View3DScreen(vm)
                            Tab.Setup -> ProjectScreen(vm, onNext = { tab = Tab.Design.ordinal })
                            Tab.Roof -> RoofScreen(vm, onDesign = { tab = Tab.Design.ordinal })
                            Tab.Design -> DesignScreen(vm)
                            Tab.Shading -> ShadingScreen(vm)
                            Tab.Finish -> FinishScreen(vm, onBom = { tab = Tab.Bom.ordinal }, onDesign = { tab = Tab.Design.ordinal })
                            Tab.Bom -> BomScreen(vm, onDesign = { tab = Tab.Design.ordinal })
                        }
                    }
                }
            }
        }
      }
    }
    }
    UpdateHost()
    if (showSettings) SettingsDialog(vm, onDismiss = { showSettings = false })
}

/** A slim instrument strip over the work area, like the header of a CAD tool: step, live design numbers, engine status, settings. */
@Composable
private fun StatusHud(vm: AppViewModel, tab: Int, onSettings: () -> Unit) {
    val dot by animateColorAsState(
        when (vm.online) { true -> Palette.Good; false -> Palette.Bad; null -> MaterialTheme.colorScheme.outline },
        tween(500), label = "dot",
    )
    val sum = (vm.design as? Load.Done)?.value?.summary
    val step = Tab.entries[tab.coerceIn(0, Tab.entries.size - 1)]
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)
            .clip(CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Column(Modifier.weight(1f)) {
            Text(vm.project.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Text(
                "SHEET ${tab + 1}  ·  ${step.label.uppercase()}", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary, maxLines = 1,
            )
        }
        Readout("MODULES", sum?.modules?.toString() ?: "–")
        Readout("kWp", sum?.let { "%.1f".format(it.kwp) } ?: "–")
        Icon(
            Icons.Rounded.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(36.dp).bounceClick(onClick = onSettings).padding(7.dp),
        )
    }
}

@Composable
private fun Readout(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/**
 * Tool rail down the left edge, as in CAD and solar-design tools: one icon per sheet, the active one lit with a marker bar,
 * a thin line running through them that fills as the survey moves forward.
 */
@Composable
private fun ToolRail(selected: Int, onSelect: (Int) -> Unit) {
    val steps = Tab.entries.filter { it.inBar }
    val idx = if (selected == Tab.Bom.ordinal) steps.lastIndex else selected.coerceIn(0, steps.lastIndex)
    Box(
        Modifier.width(58.dp).fillMaxHeight().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 6.dp, top = 8.dp, bottom = 8.dp)
            .clip(CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp)),
    ) {
        val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        val frac by animateFloatAsState(idx / steps.lastIndex.toFloat(), tween(500, easing = FastOutSlowInEasing), label = "rail-fill")
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val x = 8.dp.toPx(); val top = 28.dp.toPx(); val bot = size.height - 28.dp.toPx()
            drawLine(track, androidx.compose.ui.geometry.Offset(x, top), androidx.compose.ui.geometry.Offset(x, bot), 2.dp.toPx())
            drawLine(Palette.Sun, androidx.compose.ui.geometry.Offset(x, top), androidx.compose.ui.geometry.Offset(x, top + (bot - top) * frac), 2.dp.toPx())
        }
        Column(Modifier.fillMaxSize().padding(vertical = 8.dp), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
            steps.forEachIndexed { k, t ->
                val on = k == idx
                val done = k < idx
                val lit by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 420f), label = "tool-lit")
                val fg by animateColorAsState(if (on) Palette.Ink else if (done) Palette.Good else MaterialTheme.colorScheme.onSurfaceVariant, tween(260), label = "tool-fg")
                Column(
                    Modifier.padding(start = 10.dp).size(width = 42.dp, height = 46.dp)
                        .clip(CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp)).background(Palette.sunGradient, alpha = lit)
                        .bounceClick { onSelect(t.ordinal) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(t.icon, t.label, tint = fg, modifier = Modifier.size(20.dp).scale(1f + 0.15f * lit))
                    Text(t.label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.5.sp), color = fg, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
