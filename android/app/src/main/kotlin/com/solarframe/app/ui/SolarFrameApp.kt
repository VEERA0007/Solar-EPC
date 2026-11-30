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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
        } else Column(Modifier.fillMaxSize()) {
            TopBar(vm, onSettings = { showSettings = true })
            JourneyBar(tab)
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { dir * (it / 9) } + fadeIn(tween(300, delayMillis = 90)) +
                            androidx.compose.animation.scaleIn(tween(420, easing = FastOutSlowInEasing), initialScale = 0.95f))
                            .togetherWith(slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -dir * (it / 12) } + fadeOut(tween(140)) +
                                androidx.compose.animation.scaleOut(tween(260), targetScale = 0.97f))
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
            BottomBar(tab) { tab = it }
        }
      }
    }
    }
    UpdateHost()
    if (showSettings) SettingsDialog(vm, onDismiss = { showSettings = false })
}

@Composable
private fun TopBar(vm: AppViewModel, onSettings: () -> Unit) {
    val dot by animateColorAsState(
        when (vm.online) { true -> Palette.Good; false -> Palette.Bad; null -> MaterialTheme.colorScheme.outline },
        tween(500), label = "dot",
    )
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Palette.sunGradient), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.WbSunny, null, tint = Palette.Ink, modifier = Modifier.size(20.dp))
            }
            Column {
                Text("SolarFrame", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                    Text(
                        when (vm.online) {
                            true -> if (vm.useServer) "Server connected" else "Calculating on this phone"
                            false -> "Server not reachable"
                            null -> if (vm.useServer) "Checking server…" else "Starting the engine…"
                        },
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Icon(
            Icons.Rounded.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(44.dp).bounceClick(onClick = onSettings).padding(10.dp),
        )
    }
}

/** Progress through the survey, from site to finish: seven segments that fill as you move along, and the name of the step. */
@Composable
private fun JourneyBar(selected: Int) {
    val steps = Tab.entries.filter { it.inBar }
    val idx = if (selected == Tab.Bom.ordinal) steps.lastIndex else selected.coerceIn(0, steps.lastIndex)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            steps.forEachIndexed { i, _ ->
                val f by animateFloatAsState(if (i <= idx) 1f else 0f, tween(500, easing = FastOutSlowInEasing), label = "seg")
                Box(Modifier.weight(1f).height(5.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(1.dp)).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(if (i == idx) Palette.sunGradient else Palette.goodGradient))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            androidx.compose.animation.Crossfade(targetState = steps[idx].label, animationSpec = tween(250), label = "step-name") {
                Text("Step ${idx + 1} of ${steps.size}  ·  $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Text("${((idx + 1) * 100 / steps.size)}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The navigation is a steel ladder lying on its side: two rails with bolts, and one rung between rails for every step. The step
 * you are on is lit, the steps already climbed carry a green mark.
 */
@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val steps = Tab.entries.filter { it.inBar }
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 10.dp, vertical = 8.dp).height(70.dp)) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val railH = 7.dp.toPx(); val r = 2.4.dp.toPx()
            for (y in listOf(0f, size.height - railH)) {
                drawRect(Brush.verticalGradient(listOf(SteelLight, SteelMid, SteelDark), y, y + railH), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, railH))
                var x = 14.dp.toPx(); while (x < size.width) { boltHead(androidx.compose.ui.geometry.Offset(x, y + railH / 2), r); x += 34.dp.toPx() }
            }
        }
        Row(Modifier.fillMaxSize().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            steps.forEachIndexed { k, t ->
                val i = t.ordinal
                val on = i == selected || (t == Tab.Finish && selected == Tab.Bom.ordinal)
                val idx = if (selected == Tab.Bom.ordinal) steps.lastIndex else selected
                val done = k < idx
                val lit by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 420f), label = "rung-lit")
                val fg by animateColorAsState(if (on) Palette.Ink else if (done) Palette.Good else MaterialTheme.colorScheme.onSurfaceVariant, tween(260), label = "rung-fg")
                Box(Modifier.width(3.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(SteelDark, SteelLight, SteelDark))))
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(horizontal = 2.dp).clip(CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp))
                        .background(Palette.sunGradient, alpha = lit).bounceClick { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(t.icon, t.label, tint = fg, modifier = Modifier.size(22.dp).scale(1f + 0.18f * lit))
                    Text(t.label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp), color = fg, maxLines = 1, softWrap = false)
                }
            }
            Box(Modifier.width(3.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(SteelDark, SteelLight, SteelDark))))
        }
    }
}
