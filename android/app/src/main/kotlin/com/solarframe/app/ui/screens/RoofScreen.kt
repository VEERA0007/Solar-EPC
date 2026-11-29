package com.solarframe.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solarframe.app.data.DesignResult
import com.solarframe.app.data.Obstacle
import com.solarframe.app.data.Part
import com.solarframe.app.data.Pt
import com.solarframe.app.ui.AppViewModel
import com.solarframe.app.ui.Banner
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.asAndroidBitmap
import com.solarframe.app.data.Wand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import com.solarframe.app.ui.CardTitle
import com.solarframe.app.ui.ChipRow
import com.solarframe.app.ui.Kind
import com.solarframe.app.ui.Load
import com.solarframe.app.ui.NumberField
import com.solarframe.app.ui.PrimaryButton
import com.solarframe.app.ui.ScreenTitle
import com.solarframe.app.ui.Segmented
import com.solarframe.app.ui.SoftButton
import com.solarframe.app.ui.SoftCard
import com.solarframe.app.ui.Stagger
import com.solarframe.app.ui.TextInput
import com.solarframe.app.ui.bounceClick
import com.solarframe.app.ui.formatNumber
import com.solarframe.app.ui.theme.Palette
import kotlin.math.max
import kotlin.math.min

@Composable
fun RoofScreen(vm: AppViewModel, onDesign: () -> Unit, modifier: Modifier = Modifier) {
    val p = vm.project
    val result: DesignResult? = (vm.design as? Load.Done)?.value?.takeIf { it.usable }
    var editPart by remember { mutableStateOf<Int?>(null) }
    var newPart by remember { mutableStateOf(false) }
    var editObs by remember { mutableStateOf<Int?>(null) }
    var newObs by remember { mutableStateOf(false) }
    var tool by remember { mutableStateOf(Tool.Move) }
    var sel by remember { mutableStateOf<Sel?>(null) }
    var tolIdx by remember { mutableStateOf(1) }
    var magicBusy by remember { mutableStateOf(false) }
    var magicMsg by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val noonAz = remember(p.lat) {
        val day = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
        com.solarframe.app.data.Sun.position(p.lat, day, 12.0).azDeg.toFloat()
    }

    fun magic(wx: Double, wy: Double) {
        val m = vm.backdropMap ?: run { magicMsg = "There is no picture to look at yet."; return }
        if (magicBusy) return
        magicBusy = true; magicMsg = null
        val roof = tool == Tool.MagicRoof
        val tol = listOf(16, 30, 46)[tolIdx]
        scope.launch {
            val box = withContext(Dispatchers.Default) {
                val bmp = m.image.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                val px = IntArray(bmp.width * bmp.height)
                bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                val v = m.view
                Wand.select(px, bmp.width, bmp.height, (wx / v.mpp + v.originPx).toInt(), (v.originPy - wy / v.mpp).toInt(), tol)?.let { b ->
                    // picture pixels to sheet metres (the picture is north-up; its y runs downwards)
                    arrayOf(v.worldX(b.cx), v.worldY(b.cy), b.w * v.mpp, b.h * v.mpp, -b.turnDeg)
                }
            }
            magicBusy = false
            if (box == null) { magicMsg = "Could not find clear edges there. Try Loose or Tight, or tap nearer the middle."; return@launch }
            val (cx, cy, w, d, rot) = box
            if (roof) {
                if (w < 1.0 || d < 1.0) { magicMsg = "That area is under 1 m. Try Loose, or draw it by hand."; return@launch }
                val n = p.parts.size
                vm.edit { pr -> pr.copy(parts = pr.parts + Part("Roof ${n + 1}", cx - w / 2, cy - d / 2, w, d, rot = rot)) }
                sel = Sel(false, n); tool = Tool.Move
            } else {
                val n = p.obstacles.size
                // objects are axis-aligned boxes: take the box around the turned fit
                val rr = Math.toRadians(rot); val bw = abs(w * cos(rr)) + abs(d * sin(rr)); val bd = abs(w * sin(rr)) + abs(d * cos(rr))
                vm.edit { pr -> pr.copy(obstacles = pr.obstacles + Obstacle("Obstacle ${n + 1}", "rect", cx - bw / 2, cy - bd / 2, maxOf(bw, 0.5), maxOf(bd, 0.5), 2.0)) }
                sel = Sel(true, n); tool = Tool.Move; editObs = n
            }
        }
    }

    LazyColumn(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Stagger(0) { ScreenTitle("Roof", if (vm.map != null) "Fit the orange boxes to the roof on the satellite picture. Drag a box to move it, drag its corner dots to resize." else "Draw the usable areas and anything that casts a shadow. Get a satellite picture on the Site tab to trace the real roof.") } }

        item {
            Stagger(1) {
                SoftCard {
                    SiteEditor(
                        p.parts, p.obstacles, result, vm.backdropMap,
                        if (vm.backdropMap != null && vm.backdrop == 0) "Imagery © Esri" else null, tool, sel, { sel = it },
                        { v -> vm.edit { pr -> pr.copy(parts = v) } }, { v -> vm.edit { pr -> pr.copy(obstacles = v) } },
                        { tool = Tool.Move },
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.9f).clip(RoundedCornerShape(18.dp)),
                        onMagic = { wx, wy -> magic(wx, wy) },
                        sunAzDeg = noonAz,
                    )
                    if (vm.map != null && vm.drawing != null) Segmented(listOf("Satellite", "My drawing"), vm.backdrop, { vm.backdrop = it })
                    ChipRow(listOf("Select / move", "Draw roof area", "Draw obstacle", "Draw walkway", "Auto roof (tap)", "Auto object (tap)"), tool.ordinal) { tool = Tool.entries[it] }
                    if (tool == Tool.MagicRoof || tool == Tool.MagicObject) {
                        Text(
                            if (tool == Tool.MagicRoof) "Tap inside the roof on the picture. SolarFrame finds the roof edges by colour and fits a box. Adjust the corners after."
                            else "Tap a tank, lift room or other object. SolarFrame boxes it, then you choose what it is.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                        )
                        ChipRow(listOf("Tight", "Normal", "Loose"), tolIdx) { tolIdx = it }
                        if (magicBusy) Text("Finding the edges…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        magicMsg?.let { Banner(it, Kind.Warn) }
                        if (vm.backdropMap == null) Banner("Get the satellite picture or upload a drawing first.", Kind.Info)
                    } else if (tool != Tool.Move) Text(
                        if (tool == Tool.DrawWalkway) "Drag along the path where people will walk (at least 0.5 m wide). Modules keep off it." else "Drag on the picture to draw a box (at least 1 m).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    )
                    SelectedPanel(
                        sel, p.parts, p.obstacles,
                        onNudge = { s, dx, dy, dr ->
                            if (s.obstacle) vm.edit { pr -> pr.copy(obstacles = pr.obstacles.mapIndexed { k, o -> if (k == s.index) o.copy(x = o.x + dx, y = o.y + dy) else o }) }
                            else vm.edit { pr -> pr.copy(parts = pr.parts.mapIndexed { k, o -> if (k == s.index) o.copy(x = o.x + dx, y = o.y + dy, rot = if (dr != 0.0 && o.kind != "flush") o.rot + dr else o.rot) else o }) }
                        },
                        onEdit = { s -> if (s.obstacle) editObs = s.index else editPart = s.index },
                        onDelete = { s ->
                            if (s.obstacle) vm.edit { pr -> pr.copy(obstacles = pr.obstacles.filterIndexed { k, _ -> k != s.index }) }
                            else vm.edit { pr -> pr.copy(parts = pr.parts.filterIndexed { k, _ -> k != s.index }) }
                            sel = null
                        },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Legend(Palette.Sun, "Roof area"); Legend(Palette.Sky, "Modules"); Legend(Palette.Bad, "Obstacle"); Legend(Palette.Good, "Walkway")
                    }
                    if (vm.designIsStale) Banner("The roof or settings changed since the last design. Run the design again to refresh the modules.", Kind.Warn)
                    Text(
                        "${p.parts.size} area(s), %.0f m² of roof, ${p.obstacles.size} obstacle(s)".format(p.roofAreaM2),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item { Stagger(2) { Text("Roof areas", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground) } }
        itemsIndexed(p.parts) { i, part ->
            Stagger(3 + i) {
                EntryCard(
                    title = part.name,
                    detail = "${formatNumber(part.w, 2)} × ${formatNumber(part.d, 2)} m at (${formatNumber(part.x, 1)}, ${formatNumber(part.y, 1)})" +
                        (if (part.kind == "flush") " · flush on ${formatNumber(part.slope, 0)}° slope" else " · tilted tables") +
                        (if (part.level != 0.0) " · ${formatNumber(part.level, 2)} m higher" else ""),
                    onEdit = { editPart = i },
                    onDelete = { vm.edit { pr -> pr.copy(parts = pr.parts.filterIndexed { k, _ -> k != i }) } },
                )
            }
        }
        item { Stagger(4) { SoftButton("Add a roof area", onClick = { newPart = true }, icon = Icons.Rounded.Add) } }

        item { Stagger(5) { Text("Obstacles", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground) } }
        itemsIndexed(p.obstacles) { i, o ->
            Stagger(6 + i) {
                EntryCard(
                    title = o.name,
                    detail = (if (o.shape == "round") "Round Ø${formatNumber(o.w, 2)} m" else "${formatNumber(o.w, 2)} × ${formatNumber(o.d, 2)} m") +
                        " · ${formatNumber(o.h, 2)} m tall at (${formatNumber(o.x, 1)}, ${formatNumber(o.y, 1)})",
                    onEdit = { editObs = i },
                    onDelete = { vm.edit { pr -> pr.copy(obstacles = pr.obstacles.filterIndexed { k, _ -> k != i }) } },
                )
            }
        }
        item { Stagger(7) { SoftButton("Add an obstacle", onClick = { newObs = true }, icon = Icons.Rounded.Add) } }

        item {
            Stagger(8) {
                PrimaryButton("Next: run the design", onClick = onDesign, icon = Icons.Rounded.Engineering, modifier = Modifier.padding(vertical = 8.dp))
            }
        }
    }

    val partTarget = editPart?.let { p.parts.getOrNull(it) }
    if (newPart || partTarget != null) {
        PartDialog(
            initial = partTarget ?: Part("Roof ${p.parts.size + 1}", 0.0, 0.0, 10.0, 8.0),
            onDismiss = { newPart = false; editPart = null },
            onSave = { saved ->
                vm.edit { pr ->
                    val idx = editPart
                    pr.copy(parts = if (idx != null) pr.parts.mapIndexed { k, old -> if (k == idx) saved else old } else pr.parts + saved)
                }
                newPart = false; editPart = null
            },
        )
    }
    val obsTarget = editObs?.let { p.obstacles.getOrNull(it) }
    if (newObs || obsTarget != null) {
        ObstacleDialog(
            initial = obsTarget ?: Obstacle("Obstacle ${p.obstacles.size + 1}", "rect", 2.0, 2.0, 2.0, 2.0, 2.0),
            onDismiss = { newObs = false; editObs = null },
            onSave = { saved ->
                vm.edit { pr ->
                    val idx = editObs
                    pr.copy(obstacles = if (idx != null) pr.obstacles.mapIndexed { k, old -> if (k == idx) saved else old } else pr.obstacles + saved)
                }
                newObs = false; editObs = null
            },
        )
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color)) {}
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EntryCard(title: String, detail: String, onEdit: () -> Unit, onDelete: () -> Unit) {
    SoftCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.Edit, "Edit", tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp).bounceClick(onClick = onEdit).padding(9.dp))
            Icon(Icons.Rounded.Delete, "Delete", tint = Palette.Bad,
                modifier = Modifier.size(40.dp).bounceClick(onClick = onDelete).padding(9.dp))
        }
    }
}

// ---------------------------------------------------------------- editors

@Composable
internal fun PartDialog(initial: Part, onDismiss: () -> Unit, onSave: (Part) -> Unit) {
    var d by remember { mutableStateOf(initial) }
    val ok = d.w >= 1 && d.d >= 1 && d.name.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Roof area") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextInput("Name", d.name, { v -> d = d.copy(name = v) })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Width", d.w, { v -> d = d.copy(w = v) }, Modifier.weight(1f), "m")
                    NumberField("Depth", d.d, { v -> d = d.copy(d = v) }, Modifier.weight(1f), "m")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Left (x)", d.x, { v -> d = d.copy(x = v) }, Modifier.weight(1f), "m")
                    NumberField("Bottom (y)", d.y, { v -> d = d.copy(y = v) }, Modifier.weight(1f), "m")
                }
                if (d.kind != "flush") NumberField("Rotation (anticlockwise)", d.rot, { v -> d = d.copy(rot = v) }, suffix = "°")
                NumberField("Height above lowest roof", d.level, { v -> d = d.copy(level = v) }, suffix = "m")
                Segmented(listOf("Tilted tables", "Flush on roof"), if (d.kind == "flush") 1 else 0, { i -> d = d.copy(kind = if (i == 1) "flush" else "table") })
                if (d.kind == "flush") NumberField("Roof slope", d.slope, { v -> d = d.copy(slope = v) }, suffix = "°")
            }
        },
        confirmButton = { TextButton(onClick = { onSave(d) }, enabled = ok) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun ObstacleDialog(initial: Obstacle, onDismiss: () -> Unit, onSave: (Obstacle) -> Unit) {
    var d by remember { mutableStateOf(initial) }
    val ok = d.w > 0 && (d.shape == "round" || d.d > 0) && d.h > 0 && d.name.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Obstacle") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("What is it?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChipRow(PRESETS.map { it.label }, PRESETS.indexOfFirst { it.label == d.name }.let { if (it < 0) -1 else it }) { i ->
                    val q = PRESETS[i]
                    d = d.copy(name = q.label, shape = q.shape, w = q.w, d = if (q.shape == "round") q.w else q.d, h = q.h)
                }
                TextInput("Name", d.name, { v -> d = d.copy(name = v) })
                Segmented(listOf("Box", "Round"), if (d.shape == "round") 1 else 0, { i -> d = d.copy(shape = if (i == 1) "round" else "rect") })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(if (d.shape == "round") "Diameter" else "Width", d.w, { v -> d = d.copy(w = v) }, Modifier.weight(1f), "m")
                    if (d.shape != "round") NumberField("Depth", d.d, { v -> d = d.copy(d = v) }, Modifier.weight(1f), "m")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Left (x)", d.x, { v -> d = d.copy(x = v) }, Modifier.weight(1f), "m")
                    NumberField("Bottom (y)", d.y, { v -> d = d.copy(y = v) }, Modifier.weight(1f), "m")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Height", d.h, { v -> d = d.copy(h = v) }, Modifier.weight(1f), "m")
                    NumberField("Base level", d.base, { v -> d = d.copy(base = v) }, Modifier.weight(1f), "m")
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(d) }, enabled = ok) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SelectedPanel(sel: Sel?, parts: List<Part>, obstacles: List<Obstacle>, onNudge: (Sel, Double, Double, Double) -> Unit, onEdit: (Sel) -> Unit, onDelete: (Sel) -> Unit) {
    val name = sel?.let { if (it.obstacle) obstacles.getOrNull(it.index)?.name else parts.getOrNull(it.index)?.name }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            if (sel == null || name == null) "Tap a box to select it, then edit or delete it here." else "Selected: $name",
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
        )
        if (sel != null && name != null) {
            Icon(Icons.Rounded.Edit, "Edit details", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp).bounceClick { onEdit(sel) }.padding(9.dp))
            Icon(Icons.Rounded.Delete, "Delete", tint = Palette.Bad, modifier = Modifier.size(40.dp).bounceClick { onDelete(sel) }.padding(9.dp))
        }
    }
    if (sel != null && name != null) {
        val canTurn = !sel.obstacle && parts.getOrNull(sel.index)?.kind != "flush"
        Text("Fine adjust, 0.1 m per tap" + if (canTurn) " (1° for turn)" else "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton("◀ west", { onNudge(sel, -0.1, 0.0, 0.0) })
            SoftButton("east ▶", { onNudge(sel, 0.1, 0.0, 0.0) })
            SoftButton("▲ north", { onNudge(sel, 0.0, 0.1, 0.0) })
            SoftButton("▼ south", { onNudge(sel, 0.0, -0.1, 0.0) })
            if (canTurn) { SoftButton("⟲ 1°", { onNudge(sel, 0.0, 0.0, 1.0) }); SoftButton("⟳ 1°", { onNudge(sel, 0.0, 0.0, -1.0) }) }
        }
    }
}

private class Preset(val label: String, val shape: String, val w: Double, val d: Double, val h: Double)

/** Typical roof objects with usual sizes; picking one sets the shape, size and height (all still editable). */
private val PRESETS = listOf(
    Preset("Water tank", "round", 1.5, 1.5, 1.7),
    Preset("Lift / stair room", "rect", 2.5, 2.5, 2.6),
    Preset("AC outdoor unit", "rect", 1.0, 0.6, 1.0),
    Preset("Solar water heater", "rect", 2.0, 1.2, 1.5),
    Preset("Parapet / wall", "rect", 4.0, 0.25, 1.0),
    Preset("Chimney / vent", "round", 0.6, 0.6, 1.5),
    Preset("Antenna / pole", "round", 0.3, 0.3, 4.0),
)
