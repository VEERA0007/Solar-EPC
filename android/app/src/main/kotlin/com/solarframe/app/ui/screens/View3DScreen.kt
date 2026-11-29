package com.solarframe.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.solarframe.app.data.DesignResult
import com.solarframe.app.data.Project
import com.solarframe.app.data.Sun
import com.solarframe.app.ui.AppViewModel
import com.solarframe.app.ui.Banner
import com.solarframe.app.ui.CardTitle
import com.solarframe.app.ui.Kind
import com.solarframe.app.ui.Load
import com.solarframe.app.ui.ScreenTitle
import com.solarframe.app.ui.SoftCard
import com.solarframe.app.ui.Stagger
import com.solarframe.app.ui.bounceClick
import com.solarframe.app.ui.theme.Palette
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private class V3(val x: Double, val y: Double, val z: Double)
private class Poly3(val pts: List<V3>, val fill: Color, val stroke: Color?)
private class Seg3(val a: V3, val b: V3, val color: Color, val width: Float)
private class Scene(
    val slabs: List<Poly3>, val solids: List<Poly3>, val segs: List<Seg3>,
    /** outlines that throw shadows: each is a list of 3D points whose shadow hull is drawn */
    val casters: List<List<V3>>, val moduleQuads: List<List<V3>>,
    val cx: Double, val cy: Double, val cz: Double, val radius: Double,
    /** dimension texts anchored in 3D */
    val labels: List<Pair<V3, String>> = emptyList(),
)

private val SLAB = Color(0xFFB8C0CC)
private val WALL = Color(0xFF7C8798)
private val STEEL = Color(0xFF8FA3BF)
private val MODULE = Color(0xFF2F5FB5)

/** Boxes get five faces, shaded by direction so the shapes read as solid. */
private fun box(x: Double, y: Double, w: Double, d: Double, z0: Double, z1: Double, base: Color, out: MutableList<Poly3>) {
    fun v(a: Double, b: Double, c: Double) = V3(a, b, c)
    val p = listOf(v(x, y, z0), v(x + w, y, z0), v(x + w, y + d, z0), v(x, y + d, z0))
    val q = listOf(v(x, y, z1), v(x + w, y, z1), v(x + w, y + d, z1), v(x, y + d, z1))
    fun shade(k: Float) = if (k <= 1f) lerp(Color.Black, base, k) else lerp(base, Color.White, k - 1f)
    out += Poly3(listOf(p[0], p[1], q[1], q[0]), shade(0.82f), Color.Black.copy(alpha = 0.25f))
    out += Poly3(listOf(p[1], p[2], q[2], q[1]), shade(0.66f), Color.Black.copy(alpha = 0.25f))
    out += Poly3(listOf(p[2], p[3], q[3], q[2]), shade(0.74f), Color.Black.copy(alpha = 0.25f))
    out += Poly3(listOf(p[3], p[0], q[0], q[3]), shade(0.6f), Color.Black.copy(alpha = 0.25f))
    out += Poly3(q, shade(1.05f), Color.Black.copy(alpha = 0.3f))
}

private fun buildScene(p: Project, r: DesignResult?, showStructure: Boolean, showDims: Boolean): Scene {
    val slabs = ArrayList<Poly3>(); val solids = ArrayList<Poly3>(); val segs = ArrayList<Seg3>()
    val casters = ArrayList<List<V3>>(); val modules = ArrayList<List<V3>>()
    val bodyH = max(p.buildingHeightM, 3.0)
    val labels = ArrayList<Pair<V3, String>>()

    p.parts.forEach { pt ->
        val z = pt.level
        slabs += Poly3(listOf(V3(pt.x, pt.y, z), V3(pt.x + pt.w, pt.y, z), V3(pt.x + pt.w, pt.y + pt.d, z), V3(pt.x, pt.y + pt.d, z)), SLAB, Color(0xFF5B6678))
        // walls down to the street, and the parapet around the edge
        box(pt.x, pt.y, pt.w, pt.d, z - bodyH, z - 0.02, WALL, solids)
        val c = listOf(V3(pt.x, pt.y, z), V3(pt.x + pt.w, pt.y, z), V3(pt.x + pt.w, pt.y + pt.d, z), V3(pt.x, pt.y + pt.d, z))
        for (i in 0 until 4) {
            val a = c[i]; val b = c[(i + 1) % 4]
            segs += Seg3(V3(a.x, a.y, z + p.parapetM), V3(b.x, b.y, z + p.parapetM), Color(0xFFE5E9F0), 3f)
            segs += Seg3(V3(a.x, a.y, z), V3(a.x, a.y, z + p.parapetM), Color(0xFFE5E9F0), 2f)
        }
    }

    if (showDims) p.parts.forEach { pt ->
        val z = pt.level
        labels += V3(pt.x + pt.w / 2, pt.y, z) to "%.2f m".format(pt.w)
        labels += V3(pt.x, pt.y + pt.d / 2, z) to "%.2f m".format(pt.d)
    }

    p.obstacles.forEach { o ->
        val z0 = o.base
        if (o.isWalkway) {            // a walkway is a flat green strip: people walk on it, it casts no shadow
            val z = z0 + 0.03
            slabs += Poly3(listOf(V3(o.x, o.y, z), V3(o.x + o.w, o.y, z), V3(o.x + o.w, o.y + o.d, z), V3(o.x, o.y + o.d, z)), Palette.Good.copy(alpha = 0.85f), Color(0xFF15803D))
            if (showDims) labels += V3(o.x + o.w / 2, o.y + o.d / 2, z) to "${o.name} ${"%.1f".format(o.w)}×${"%.1f".format(o.d)} m"
            return@forEach
        }
        if (showDims) labels += V3(o.x + o.w / 2, o.y + o.d / 2, z0 + o.h) to "${o.name} h ${"%.2f".format(o.h)} m"
        if (o.shape == "round") {
            val n = 14; val rad = o.w / 2; val cx = o.x + rad; val cy = o.y + rad
            val ring0 = (0 until n).map { k -> val a = 2 * PI * k / n; V3(cx + rad * cos(a), cy + rad * sin(a), z0) }
            val ring1 = ring0.map { V3(it.x, it.y, z0 + o.h) }
            for (k in 0 until n) {
                val k2 = (k + 1) % n
                val tone = (0.62 + 0.38 * (0.5 + 0.5 * cos(2 * PI * k / n))).toFloat()
                solids += Poly3(listOf(ring0[k], ring0[k2], ring1[k2], ring1[k]), lerp(Color.Black, Palette.Bad, tone), null)
            }
            solids += Poly3(ring1, Palette.Bad, Color.Black.copy(alpha = 0.3f))
            casters += ring0 + ring1
        } else {
            box(o.x, o.y, o.w, o.d, z0, z0 + o.h, Palette.Bad, solids)
            casters += listOf(
                V3(o.x, o.y, z0), V3(o.x + o.w, o.y, z0), V3(o.x + o.w, o.y + o.d, z0), V3(o.x, o.y + o.d, z0),
                V3(o.x, o.y, z0 + o.h), V3(o.x + o.w, o.y, z0 + o.h), V3(o.x + o.w, o.y + o.d, z0 + o.h), V3(o.x, o.y + o.d, z0 + o.h),
            )
        }
    }

    if (r != null && r.usable) {
        val tilt = Math.toRadians(r.summary?.tiltDeg ?: p.tiltDeg ?: 15.0)
        val low = p.lowEdgeMm / 1000.0
        r.tables.forEach { t ->
            if (t.cells.isEmpty()) return@forEach
            val all = t.cells.flatten()
            val minY = all.minOf { it.y }; val maxY = all.maxOf { it.y }
            val minX = all.minOf { it.x }; val maxX = all.maxOf { it.x }
            fun zAt(y: Double) = low + (y - minY) * tan(tilt)
            val real = t.cellZ.size == t.cells.size
            t.cells.forEachIndexed { ci, c ->
                val quad = if (real && c.size == 4) {
                    val (zb, zf) = t.cellZ[ci]
                    c.mapIndexed { k, q -> V3(q.x, q.y, if (k < 2) zb else zf) }
                } else c.map { V3(it.x, it.y, zAt(it.y)) }
                solids += Poly3(quad, MODULE, Color.White.copy(alpha = 0.7f))
                modules += quad
            }
            if (showDims && real) {
                val zs = t.cellZ.flatMap { listOf(it.first, it.second) }
                labels += V3((minX + maxX) / 2, minY, zs.min()) to "low edge %.2f m".format(zs.min())
                labels += V3((minX + maxX) / 2, maxY, zs.max()) to "high edge %.2f m".format(zs.max())
            }
            if (showStructure && r.structure == null) {
                // schematic frame: a column pair every ~2.4 m, a rafter between them, and a purlin along each rail
                val bays = max(1, ceil((maxX - minX) / 2.4).toInt())
                val zTop = zAt(maxY)
                for (i in 0..bays) {
                    val x = minX + (maxX - minX) * i / bays
                    segs += Seg3(V3(x, minY, 0.0), V3(x, minY, low), STEEL, 4f)
                    segs += Seg3(V3(x, maxY, 0.0), V3(x, maxY, zTop), STEEL, 4f)
                    segs += Seg3(V3(x, minY, low), V3(x, maxY, zTop), Color(0xFFFFC857), 3f)
                    if (i < bays) {
                        val xn = minX + (maxX - minX) * (i + 1) / bays
                        segs += Seg3(V3(x, minY, low), V3(xn, maxY, zTop), Color(0xFF6FD0C5), 2f)
                    }
                }
                segs += Seg3(V3(minX, minY, low), V3(maxX, minY, low), Color(0xFFFFC857), 3f)
                segs += Seg3(V3(minX, maxY, zTop), V3(maxX, maxY, zTop), Color(0xFFFFC857), 3f)
            }
        }
    }

    if (showStructure) r?.structure?.members?.forEach { m ->
        val col = when (m.role) { 0 -> STEEL; 1 -> Color(0xFFFFC857); 2 -> Color(0xFF6FD0C5); else -> Color(0xFFE8788A) }
        val w = when (m.role) { 0 -> 5f; 1 -> 3.5f; else -> 2.5f }
        segs += Seg3(V3(m.x1.toDouble(), m.y1.toDouble(), m.z1.toDouble()), V3(m.x2.toDouble(), m.y2.toDouble(), m.z2.toDouble()), col, w)
    }

    val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
    p.parts.forEach { xs += it.x; xs += it.x + it.w; ys += it.y; ys += it.y + it.d }
    p.obstacles.forEach { xs += it.x; xs += it.x + it.w; ys += it.y; ys += it.y + it.d }
    val x0 = xs.minOrNull() ?: -5.0; val x1 = xs.maxOrNull() ?: 5.0
    val y0 = ys.minOrNull() ?: -5.0; val y1 = ys.maxOrNull() ?: 5.0
    val rad = max(sqrt(((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0))) / 2.0, 4.0)
    return Scene(slabs, solids, segs, casters, modules, (x0 + x1) / 2, (y0 + y1) / 2, 0.8, rad, labels)
}

private class Op(val depth: Double, val draw: DrawScope.() -> Unit)

@Composable
fun View3DScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val p = vm.project
    val result: DesignResult? = (vm.design as? Load.Done)?.value?.takeIf { it.usable }
    var showShadows by remember { mutableStateOf(true) }
    var showStructure by remember { mutableStateOf(true) }
    var showDims by remember { mutableStateOf(false) }
    val scene = remember(p.parts, p.obstacles, p.buildingHeightM, p.parapetM, p.lowEdgeMm, p.tiltDeg, result, showStructure, showDims) {
        buildScene(p, result, showStructure, showDims)
    }

    var yaw by remember { mutableFloatStateOf(0.55f) }
    var pitch by remember { mutableFloatStateOf(0.62f) }
    var dist by remember(scene.radius) { mutableFloatStateOf((scene.radius * 2.8).toFloat()) }

    val today = remember { Calendar.getInstance().get(Calendar.DAY_OF_YEAR) }
    var dayChoice by remember { mutableIntStateOf(0) }
    val days = listOf("Today" to today, "Summer 21 Jun" to 172, "Equinox 21 Mar" to 80, "Winter 21 Dec" to 355)
    var hour by remember { mutableFloatStateOf(10.5f) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        if (playing) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                hour += (now - last) / 1e9f * 1.1f
                if (hour > 18.5f) hour = 5.5f
                last = now
            }
        }
    }
    val sun = Sun.position(p.lat, days[dayChoice].second, hour.toDouble())

    LazyColumn(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Stagger(0) { ScreenTitle("3D view", "Turn the roof around with one finger, pinch to zoom. Move the sun across the sky at your exact location.") } }
        item {
            Stagger(1) {
                SoftCard {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))) {
                        Scene3D(
                            scene, sun, showShadows, yaw, pitch, dist,
                            onOrbit = { dy, dp, z -> yaw -= dy; pitch = (pitch + dp).coerceIn(0.08f, 1.5f); dist = (dist / z).coerceIn((scene.radius * 0.8).toFloat(), (scene.radius * 9).toFloat()) },
                            Modifier.fillMaxSize(),
                        )
                        com.solarframe.app.ui.RoboCompass(Modifier.align(Alignment.TopEnd).padding(8.dp), Math.toDegrees(yaw.toDouble()).toFloat(), if (sun.up) sun.azDeg.toFloat() else null)
                    }
                    Text(
                        if (sun.up) "Sun ${sun.altDeg.toInt()}° high, from ${compass(sun.azDeg)}  ·  solar time ${clock(hour)}" else "The sun is below the horizon at ${clock(hour)}.",
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play the day",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(50)).background(Palette.sunGradient).bounceClick { playing = !playing }.padding(10.dp),
                        )
                        Slider(value = hour, onValueChange = { hour = it; playing = false }, valueRange = 5.5f..18.5f, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        days.forEachIndexed { i, d -> Chip(d.first, dayChoice == i) { dayChoice = i } }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Chip("Shadows", showShadows) { showShadows = !showShadows }
                        Chip("Structure", showStructure) { showStructure = !showStructure }
                        Chip("Dimensions", showDims) { showDims = !showDims }
                        Icon(
                            Icons.Rounded.Refresh, "Reset the view", tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp).bounceClick { yaw = 0.55f; pitch = 0.62f; dist = (scene.radius * 2.8).toFloat() }.padding(9.dp),
                        )
                    }
                }
            }
        }
        item {
            Stagger(2) {
                SoftCard {
                    CardTitle("What you are looking at")
                    if (result == null) Banner("No modules yet. Run the design (Design tab) and they appear here on their frames.", Kind.Info)
                    (vm.shading as? Load.Done)?.value?.takeIf { it.state != "missing" }?.let {
                        Banner("Yearly near-shading loss for this roof: ${"%.1f".format(it.totalLossPct)} %  (details in the Shade tab).", Kind.Good)
                    }
                    Text(
                        "Latitude ${"%.4f".format(p.lat)}°, longitude ${"%.4f".format(p.lon)}°. The sun position is calculated for this spot. " +
                            (if (result?.structure != null) "Modules sit on the real analysed frame: columns (grey), rafters (amber), purlins (teal), braces (red). Switch on Dimensions to see lengths and heights. Walkways are green and cast no shadow."
                            else "Modules are drawn at the design tilt facing south and the frame is a schematic. Run the design to see the real members."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    result?.structure?.let { st ->
                        Text("Steel: ${st.rows.sumOf { it.pieces }} pieces, ${"%.0f".format(st.totalKg)} kg in total (full schedule on the Finish tab).", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label, style = MaterialTheme.typography.labelMedium,
        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
            .bounceClick(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

private fun clock(h: Float): String { val m = ((h - h.toInt()) * 60).toInt(); return "%d:%02d".format(h.toInt(), m) }

private fun compass(az: Double): String =
    listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((az + 22.5) % 360) / 45).toInt().coerceIn(0, 7)]

@Composable
private fun Scene3D(
    sc: Scene, sun: Sun.Pos, shadows: Boolean, yaw: Float, pitch: Float, dist: Float,
    onOrbit: (Float, Float, Float) -> Unit, modifier: Modifier,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val skyTop = if (sun.up) Color(0xFF8EC5FF) else Color(0xFF0B1226)
    val skyBottom = if (sun.up) Color(0xFFEAF4FF) else Color(0xFF1B2A4A)
    Canvas(
        modifier.clipToBounds().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(skyTop, skyBottom)))
            .pointerInput(Unit) { detectTransformGestures { _, pan, zoom, _ -> onOrbit(pan.x * 0.008f, pan.y * 0.008f, zoom) } },
    ) {
        val w = size.width; val h = size.height
        val tx = sc.cx; val ty = sc.cy; val tz = sc.cz
        val ex = tx + dist * cos(pitch) * sin(yaw); val ey = ty - dist * cos(pitch) * cos(yaw); val ez = tz + dist * sin(pitch)
        var fx = tx - ex; var fy = ty - ey; var fz = tz - ez
        val fl = sqrt(fx * fx + fy * fy + fz * fz); fx /= fl; fy /= fl; fz /= fl
        var rx = fy; var ry = -fx; val rl = sqrt(rx * rx + ry * ry); rx /= rl; ry /= rl
        val ux = ry * fz; val uy = -rx * fz; val uz = rx * fy - ry * fx
        val focal = min(w, h) * 1.15

        fun proj(v: V3): Offset? {
            val dx = v.x - ex; val dy = v.y - ey; val dz = v.z - ez
            val zc = dx * fx + dy * fy + dz * fz
            if (zc < 0.3) return null
            return Offset((w / 2 + (dx * rx + dy * ry) / zc * focal).toFloat(), (h / 2 - (dx * ux + dy * uy + dz * uz) / zc * focal).toFloat())
        }
        fun depthOf(pts: List<V3>): Double {
            var sx = 0.0; var sy = 0.0; var sz = 0.0
            pts.forEach { sx += it.x; sy += it.y; sz += it.z }
            val n = pts.size
            val dx = sx / n - ex; val dy = sy / n - ey; val dz = sz / n - ez
            return dx * fx + dy * fy + dz * fz
        }
        fun path(pts: List<V3>): Path? {
            val out = Path()
            pts.forEachIndexed { i, v -> val o = proj(v) ?: return null; if (i == 0) out.moveTo(o.x, o.y) else out.lineTo(o.x, o.y) }
            out.close(); return out
        }

        // the ground the roof sits on: a soft disc so the roof does not float in the sky
        val g = sc.radius * 3.2
        path(listOf(V3(sc.cx - g, sc.cy - g, -sc.cz - 3.0), V3(sc.cx + g, sc.cy - g, -sc.cz - 3.0), V3(sc.cx + g, sc.cy + g, -sc.cz - 3.0), V3(sc.cx - g, sc.cy + g, -sc.cz - 3.0)))
            ?.let { drawPath(it, if (sun.up) Color(0xFFCFE3C9) else Color(0xFF1F2B3F)) }

        sc.slabs.forEach { s -> path(s.pts)?.let { drawPath(it, s.fill); s.stroke?.let { c -> drawPath(it, c, style = Stroke(2f)) } } }

        if (shadows && sun.up) {
            sc.casters.forEach { pts ->
                val sh = pts.mapNotNull { Sun.shadow(sun, it.x, it.y, it.z, 0.0) }
                if (sh.size >= 3) path(Sun.hull(sh).map { V3(it.first, it.second, 0.01) })?.let { drawPath(it, Color.Black.copy(alpha = 0.32f)) }
            }
            sc.moduleQuads.forEach { q ->
                val sh = q.mapNotNull { Sun.shadow(sun, it.x, it.y, it.z, 0.0) }
                if (sh.size == 4) path(sh.map { V3(it.first, it.second, 0.01) })?.let { drawPath(it, Color.Black.copy(alpha = 0.3f)) }
            }
        }

        val ops = ArrayList<Op>(sc.solids.size + sc.segs.size)
        sc.solids.forEach { s ->
            val pth = path(s.pts) ?: return@forEach
            ops += Op(depthOf(s.pts)) { drawPath(pth, s.fill); s.stroke?.let { drawPath(pth, it, style = Stroke(1.5f)) } }
        }
        sc.segs.forEach { s ->
            val a = proj(s.a) ?: return@forEach; val b = proj(s.b) ?: return@forEach
            ops += Op(depthOf(listOf(s.a, s.b))) { drawLine(s.color, a, b, s.width, StrokeCap.Round) }
        }
        ops.sortByDescending { it.depth }
        ops.forEach { it.draw(this) }

        sc.labels.forEach { (v, txt) ->
            val o = proj(v) ?: return@forEach
            val lay = measurer.measure(txt, androidx.compose.ui.text.TextStyle(fontSize = 10.sp, color = Color(0xFF0F172A)))
            val tl = Offset(o.x - lay.size.width / 2f, o.y - lay.size.height / 2f)
            drawRoundRect(Color.White.copy(alpha = 0.85f), tl - Offset(4f, 2f), androidx.compose.ui.geometry.Size(lay.size.width + 8f, lay.size.height + 4f), androidx.compose.ui.geometry.CornerRadius(6f))
            drawText(lay, topLeft = tl)
        }

        // the sun itself, in its real direction
        if (sun.up) {
            val s = sc.radius * 3.0
            val sunPos = V3(sc.cx + sun.dx * s, sc.cy + sun.dy * s, sc.cz + sun.dz * s)
            val o = proj(sunPos)
            val c = proj(V3(sc.cx, sc.cy, sc.cz))
            if (o != null && o.x in 0f..w && o.y in 0f..h) {
                if (c != null) drawLine(Palette.Sun.copy(alpha = 0.55f), c, o, 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
                drawCircle(Palette.Sun.copy(alpha = 0.3f), 30f, o); drawCircle(Palette.Sun, 15f, o)
            }
        }
        // north arrow: a short line on the ground pointing north
        val n0 = proj(V3(sc.cx - sc.radius * 1.2, sc.cy - sc.radius * 1.2, 0.0)); val n1 = proj(V3(sc.cx - sc.radius * 1.2, sc.cy - sc.radius * 0.7, 0.0))
        if (n0 != null && n1 != null) { drawLine(Color(0xFF334155), n0, n1, 4f, StrokeCap.Round); drawCircle(Color(0xFF334155), 7f, n1) }
    }
}
