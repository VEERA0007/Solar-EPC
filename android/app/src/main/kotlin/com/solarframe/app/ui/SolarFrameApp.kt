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

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { dir * (it / 5) } + fadeIn(tween(320)))
                            .togetherWith(slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -dir * (it / 6) } + fadeOut(tween(200)))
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

/** A floating pill bar; the highlight glides to the selected tab and the icon lifts a little. */
@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Tab.entries.forEachIndexed { i, t ->
                if (!t.inBar) return@forEachIndexed
                val on = i == selected || (t == Tab.Finish && selected == Tab.Bom.ordinal)
                val bg by animateColorAsState(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent, tween(300), label = "tab-bg")
                val fg by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, tween(300), label = "tab-fg")
                val lift by animateDpAsState(if (on) (-2).dp else 0.dp, tween(300), label = "tab-lift")
                val grow by animateFloatAsState(if (on) 1f else 0f, tween(300), label = "tab-grow")
                Column(
                    Modifier.weight(1f + 0.35f * grow).clip(RoundedCornerShape(22.dp)).background(bg)
                        .bounceClick { onSelect(i) }.padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(t.icon, t.label, tint = fg, modifier = Modifier.size(24.dp).offset(y = lift))
                    Text(t.label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
                }
            }
        }
    }
}
