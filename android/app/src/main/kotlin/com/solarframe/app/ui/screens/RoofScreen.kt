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
import com.solarframe.app.ui.CardTitle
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

    LazyColumn(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Stagger(0) { ScreenTitle("Roof", "Draw the usable areas and anything that casts a shadow. Pinch to zoom, drag to pan, double-tap to reset.") } }

        item {
            Stagger(1) {
                SoftCard {
                    RoofCanvas(p.parts, p.obstacles, result, Modifier.fillMaxWidth().aspectRatio(1.1f).clip(RoundedCornerShape(18.dp)))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Legend(Palette.Sun, "Roof area"); Legend(Palette.Sky, "Modules"); Legend(Palette.Bad, "Obstacle")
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

// ---------------------------------------------------------------- the plan view

@Composable
private fun RoofCanvas(parts: List<Part>, obstacles: List<Obstacle>, result: DesignResult?, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val bg = MaterialTheme.colorScheme.surfaceContainerHigh
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val reveal = remember { Animatable(0f) }
    val cellCount = result?.tables?.sumOf { it.cells.size } ?: 0
    LaunchedEffect(result) {
        reveal.snapTo(0f)
        if (result != null) reveal.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
    }
    val density = LocalDensity.current

    // world bounds from everything that is drawn
    val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
    parts.forEach { xs += it.x; xs += it.x + it.w; ys += it.y; ys += it.y + it.d }
    obstacles.forEach { xs += it.x; xs += it.x + it.w; ys += it.y; ys += it.y + (if (it.shape == "round") it.w else it.d) }
    result?.tables?.forEach { t -> t.cells.forEach { c -> c.forEach { q -> xs += q.x; ys += q.y } } }
    val minX = xs.minOrNull() ?: 0.0; val maxX = max(xs.maxOrNull() ?: 10.0, minX + 1.0)
    val minY = ys.minOrNull() ?: 0.0; val maxY = max(ys.maxOrNull() ?: 10.0, minY + 1.0)

    Canvas(
        modifier.background(bg)
            .pointerInput(Unit) {
                detectTransformGestures { _, dragged, scaled, _ ->
                    zoom = (zoom * scaled).coerceIn(0.6f, 8f)
                    pan += dragged
                }
            }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { zoom = 1f; pan = Offset.Zero }) },
    ) {
        val pad = with(density) { 22.dp.toPx() }
        val base = min((size.width - 2 * pad) / (maxX - minX).toFloat(), (size.height - 2 * pad) / (maxY - minY).toFloat())
        val s = base * zoom
        val cx = size.width / 2f + pan.x; val cy = size.height / 2f + pan.y
        val mx = (minX + maxX) / 2.0; val my = (minY + maxY) / 2.0
        fun px(x: Double) = cx + ((x - mx) * s).toFloat()
        fun py(y: Double) = cy - ((y - my) * s).toFloat()

        // metre grid, thin lines every 1, 5 or 10 m depending on zoom
        val step = when { s > 40 -> 1.0; s > 12 -> 5.0; else -> 10.0 }
        var gx = Math.floor(minX / step) * step - step * 2
        while (gx <= maxX + step * 2) { drawLine(grid, Offset(px(gx), 0f), Offset(px(gx), size.height), 1f); gx += step }
        var gy = Math.floor(minY / step) * step - step * 2
        while (gy <= maxY + step * 2) { drawLine(grid, Offset(0f, py(gy)), Offset(size.width, py(gy)), 1f); gy += step }

        val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
        parts.forEach { part ->
            val tl = Offset(px(part.x), py(part.y + part.d))
            val sz = Size((part.w * s).toFloat(), (part.d * s).toFloat())
            drawRect(Palette.Sun.copy(alpha = 0.13f), tl, sz)
            drawRect(Palette.Sun, tl, sz, style = Stroke(width = 3f, pathEffect = dash))
            drawLabel(measurer, part.name, tl + Offset(10f, 8f), labelColor)
        }

        // modules, revealed table by table, cell by cell
        if (result != null && cellCount > 0) {
            val shown = reveal.value * cellCount
            var n = 0
            result.tables.forEach { t ->
                t.cells.forEach { c ->
                    val k = n++
                    if (k < shown) {
                        val a = ((shown - k)).coerceIn(0f, 1f)
                        val path = Path().apply {
                            c.forEachIndexed { i, q -> if (i == 0) moveTo(px(q.x), py(q.y)) else lineTo(px(q.x), py(q.y)) }
                            close()
                        }
                        drawPath(path, Palette.Sky.copy(alpha = 0.78f * a))
                        drawPath(path, Color.White.copy(alpha = 0.55f * a), style = Stroke(width = 1.4f))
                    }
                }
            }
        }

        obstacles.forEach { o ->
            if (o.shape == "round") {
                val r = (o.w / 2 * s).toFloat()
                val c = Offset(px(o.x + o.w / 2), py(o.y + o.w / 2))
                drawCircle(Palette.Bad.copy(alpha = 0.35f), r, c)
                drawCircle(Palette.Bad, r, c, style = Stroke(3f))
            } else {
                val tl = Offset(px(o.x), py(o.y + o.d)); val sz = Size((o.w * s).toFloat(), (o.d * s).toFloat())
                drawRect(Palette.Bad.copy(alpha = 0.35f), tl, sz)
                drawRect(Palette.Bad, tl, sz, style = Stroke(3f))
            }
        }

        // north arrow and scale bar
        drawLabel(measurer, "N ↑  (sheet up)", Offset(size.width - with(density) { 104.dp.toPx() }, 8f), labelColor)
        val barM = if (s > 40) 5.0 else if (s > 12) 10.0 else 20.0
        val x0 = pad; val y0 = size.height - pad * 0.7f
        drawLine(labelColor, Offset(x0, y0), Offset(x0 + (barM * s).toFloat(), y0), 4f)
        drawLabel(measurer, "${barM.toInt()} m", Offset(x0, y0 - with(density) { 18.dp.toPx() }), labelColor)
    }
}

private fun DrawScope.drawLabel(m: androidx.compose.ui.text.TextMeasurer, text: String, at: Offset, color: Color) {
    drawText(m, text, at, TextStyle(color = color, fontSize = 11.sp))
}

// ---------------------------------------------------------------- editors

@Composable
private fun PartDialog(initial: Part, onDismiss: () -> Unit, onSave: (Part) -> Unit) {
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
private fun ObstacleDialog(initial: Obstacle, onDismiss: () -> Unit, onSave: (Obstacle) -> Unit) {
    var d by remember { mutableStateOf(initial) }
    val ok = d.w > 0 && (d.shape == "round" || d.d > 0) && d.h > 0 && d.name.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Obstacle") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
