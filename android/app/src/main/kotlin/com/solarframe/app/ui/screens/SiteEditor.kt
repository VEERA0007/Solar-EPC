package com.solarframe.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.hypot
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solarframe.app.data.DesignResult
import com.solarframe.app.data.Obstacle
import com.solarframe.app.data.Part
import com.solarframe.app.data.SiteMapState
import com.solarframe.app.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class Tool { Move, DrawRoof, DrawObstacle, DrawWalkway, MagicRoof, MagicObject }

/** The roof area or obstacle currently selected in the editor. */
data class Sel(val obstacle: Boolean, val index: Int)

/** A box in sheet metres; (x, y) is the corner before it is turned by [rot] degrees about its centre. */
private class WRect(val x: Double, val y: Double, val w: Double, val d: Double, val rot: Double = 0.0) {
    val cx get() = x + w / 2
    val cy get() = y + d / 2
}

private fun Part.rect() = WRect(x, y, w, d, if (kind == "flush") 0.0 else rot)
private fun Obstacle.rect() = WRect(x, y, w, if (shape == "round") w else d)
private fun snap(v: Double) = Math.round(v * 10.0) / 10.0

/** Corners counter-clockwise from the lower-left, turned by the box's rotation. */
private fun corners(r: WRect): List<Pair<Double, Double>> {
    val c = cos(Math.toRadians(r.rot)); val s = sin(Math.toRadians(r.rot))
    return listOf(-r.w / 2 to -r.d / 2, r.w / 2 to -r.d / 2, r.w / 2 to r.d / 2, -r.w / 2 to r.d / 2)
        .map { (a, b) -> (r.cx + a * c - b * s) to (r.cy + a * s + b * c) }
}

private fun contains(r: WRect, x: Double, y: Double): Boolean {
    val c = cos(Math.toRadians(-r.rot)); val s = sin(Math.toRadians(-r.rot))
    val dx = x - r.cx; val dy = y - r.cy
    val lx = dx * c - dy * s; val ly = dx * s + dy * c
    return abs(lx) <= r.w / 2 && abs(ly) <= r.d / 2
}

/** The mapping between roof-sheet metres and screen pixels for the current zoom and pan. */
private class Xf(val s: Float, val cx: Float, val cy: Float, val mx: Double, val my: Double) {
    fun px(x: Double) = cx + ((x - mx) * s).toFloat()
    fun py(y: Double) = cy - ((y - my) * s).toFloat()
    fun wx(p: Float) = mx + (p - cx) / s
    fun wy(p: Float) = my - (p - cy) / s
}

private fun fitBounds(parts: List<Part>, obstacles: List<Obstacle>): DoubleArray {
    val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
    parts.forEach { p -> corners(p.rect()).forEach { xs += it.first; ys += it.second } }
    obstacles.forEach { val r = it.rect(); xs += r.x; xs += r.x + r.w; ys += r.y; ys += r.y + r.d }
    var x0 = xs.minOrNull() ?: -8.0; var x1 = xs.maxOrNull() ?: 8.0
    var y0 = ys.minOrNull() ?: -8.0; var y1 = ys.maxOrNull() ?: 8.0
    x0 -= 6; x1 += 6; y0 -= 6; y1 += 6
    if (x1 - x0 < 30) { val m = (x0 + x1) / 2; x0 = m - 15; x1 = m + 15 }
    if (y1 - y0 < 30) { val m = (y0 + y1) / 2; y0 = m - 15; y1 = m + 15 }
    return doubleArrayOf(x0, x1, y0, y1)
}

/**
 * The roof plan on top of the satellite picture or the uploaded drawing. One finger on a shape moves it, on a corner dot
 * resizes it, on the round knob above a roof box turns it. One finger on empty ground pans (or draws, when a draw tool is
 * chosen); two fingers pinch-zoom.
 */
@Composable
fun SiteEditor(
    parts: List<Part>, obstacles: List<Obstacle>, result: DesignResult?, map: SiteMapState?, attribution: String?,
    tool: Tool, sel: Sel?, onSel: (Sel?) -> Unit,
    onParts: (List<Part>) -> Unit, onObstacles: (List<Obstacle>) -> Unit, onDrawn: () -> Unit,
    modifier: Modifier = Modifier,
    onMagic: (Double, Double) -> Unit = { _, _ -> },
    sunAzDeg: Float? = null,
) {
    val measurer = rememberTextMeasurer()
    val partsU by rememberUpdatedState(parts)
    val obsU by rememberUpdatedState(obstacles)
    val toolU by rememberUpdatedState(tool)
    val selU by rememberUpdatedState(sel)
    val onSelU by rememberUpdatedState(onSel)
    val onPartsU by rememberUpdatedState(onParts)
    val onObsU by rememberUpdatedState(onObstacles)
    val onDrawnU by rememberUpdatedState(onDrawn)
    val onMagicU by rememberUpdatedState(onMagic)
    var finger by remember { mutableStateOf<Offset?>(null) }
    var snapAt by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var draft by remember { mutableStateOf<WRect?>(null) }
    val fit = remember(map?.view?.lat, map?.view?.lon, map == null) { fitBounds(parts, obstacles) }

    val xf = run {
        val w = max(boxSize.width, 1).toFloat(); val h = max(boxSize.height, 1).toFloat()
        val base = min(w / (fit[1] - fit[0]).toFloat(), h / (fit[3] - fit[2]).toFloat())
        Xf(base * zoom, w / 2f + pan.x, h / 2f + pan.y, (fit[0] + fit[1]) / 2, (fit[2] + fit[3]) / 2)
    }
    val xfU by rememberUpdatedState(xf)

    val reveal = remember { Animatable(0f) }
    val mapFade = remember { Animatable(0f) }
    LaunchedEffect(result) { reveal.snapTo(0f); if (result != null) reveal.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    LaunchedEffect(map) { mapFade.snapTo(0f); if (map != null) mapFade.animateTo(1f, tween(700)) }
    val cellCount = result?.tables?.sumOf { it.cells.size } ?: 0

    val bg = MaterialTheme.colorScheme.surfaceContainerHigh
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(modifier) {
    Canvas(
        Modifier.fillMaxSize().onSizeChanged { boxSize = it }.clipToBounds().background(bg).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val slop = viewConfiguration.touchSlop
                val handleR = 30.dp.toPx()
                val knobGap = 34.dp.toPx()
                val x0 = xfU
                val start = down.position
                val startW = x0.wx(start.x) to x0.wy(start.y)

                fun rectOf(s: Sel): WRect? = if (s.obstacle) obsU.getOrNull(s.index)?.rect() else partsU.getOrNull(s.index)?.rect()
                fun canTurn(s: Sel) = !s.obstacle && partsU.getOrNull(s.index)?.let { it.kind != "flush" } == true
                fun minSide(s: Sel) = if (s.obstacle) 0.5 else 1.0
                fun applyRect(s: Sel, r: WRect) {
                    if (s.obstacle) onObsU(obsU.mapIndexed { i, o ->
                        if (i != s.index) o else o.copy(x = r.x, y = r.y, w = r.w, d = if (o.shape == "round") r.w else r.d)
                    }) else onPartsU(partsU.mapIndexed { i, p -> if (i != s.index) p else p.copy(x = r.x, y = r.y, w = r.w, d = r.d, rot = r.rot) })
                }
                fun others(skip: Sel?): List<Pair<Double, Double>> {
                    val out = ArrayList<Pair<Double, Double>>()
                    partsU.forEachIndexed { i, p -> if (skip != Sel(false, i)) out += corners(p.rect()) }
                    obsU.forEachIndexed { i, o -> if (skip != Sel(true, i)) out += corners(o.rect()) }
                    return out
                }
                /** a point snaps to a neighbouring corner when close, otherwise to the 0.1 m grid */
                fun snapTo(wx: Double, wy: Double, skip: Sel?): Pair<Double, Double> {
                    val thr = (12.dp.toPx() / x0.s).toDouble()
                    var best: Pair<Double, Double>? = null; var bd = thr
                    for (k in others(skip)) { val d = hypot(k.first - wx, k.second - wy); if (d < bd) { bd = d; best = k } }
                    snapAt = best
                    return best ?: (snap(wx) to snap(wy))
                }
                /** a moved box slides onto a neighbouring corner when one of its corners comes close */
                fun snapMove(r: WRect, skip: Sel?): WRect {
                    val thr = (12.dp.toPx() / x0.s).toDouble()
                    val cand = others(skip)
                    var bd = thr; var dx = 0.0; var dy = 0.0; var hit: Pair<Double, Double>? = null
                    for (c in corners(r)) for (k in cand) {
                        val d = hypot(k.first - c.first, k.second - c.second)
                        if (d < bd) { bd = d; dx = k.first - c.first; dy = k.second - c.second; hit = k }
                    }
                    snapAt = hit
                    return if (hit != null) WRect(r.x + dx, r.y + dy, r.w, r.d, r.rot) else r
                }
                fun hitBody(px: Offset): Sel? {
                    val x = x0.wx(px.x); val y = x0.wy(px.y)
                    selU?.let { s -> rectOf(s)?.let { if (contains(it, x, y)) return s } }
                    for (i in obsU.indices.reversed()) if (contains(obsU[i].rect(), x, y)) return Sel(true, i)
                    for (i in partsU.indices.reversed()) if (contains(partsU[i].rect(), x, y)) return Sel(false, i)
                    return null
                }
                /** screen position of the round turn knob of a roof box: out from the middle of its top edge */
                fun knob(r: WRect): Offset {
                    val cs = corners(r)
                    val mid = Offset(x0.px((cs[2].first + cs[3].first) / 2), x0.py((cs[2].second + cs[3].second) / 2))
                    val ctr = Offset(x0.px(r.cx), x0.py(r.cy))
                    val v = mid - ctr; val l = v.getDistance().coerceAtLeast(1f)
                    return mid + v * (knobGap / l)
                }

                // what is under the finger: the turn knob, a corner dot of the selected shape, or nothing special
                var onKnob = false
                var cornerIdx = -1
                selU?.let { s ->
                    rectOf(s)?.let { r ->
                        if (canTurn(s) && (knob(r) - start).getDistance() <= handleR) onKnob = true
                        else corners(r).forEachIndexed { i, c ->
                            if ((Offset(x0.px(c.first), x0.py(c.second)) - start).getDistance() <= handleR && cornerIdx < 0) cornerIdx = i
                        }
                    }
                }

                var moved = false; var multi = false
                var kind = 0 // 1 resize, 2 move, 3 draw, 4 pan, 5 turn
                var target: Sel? = null
                var origin: WRect? = null
                var lastPan = start

                while (true) {
                    val ev = awaitPointerEvent()
                    val pressed = ev.changes.count { it.pressed }
                    if (pressed == 0) break
                    if (pressed >= 2) {
                        multi = true; draft = null
                        val z = ev.calculateZoom(); val c = ev.calculateCentroid()
                        if (c.isSpecified) {
                            val c0 = c - Offset(boxSize.width / 2f, boxSize.height / 2f)
                            val newZoom = (zoom * z).coerceIn(0.4f, 14f)
                            val f = newZoom / zoom
                            pan = c0 - (c0 - pan) * f + ev.calculatePan()
                            zoom = newZoom
                        }
                        ev.changes.forEach { it.consume() }
                        continue
                    }
                    if (multi) continue
                    val c = ev.changes.first()
                    if (!moved && (c.position - start).getDistance() > slop) {
                        moved = true
                        lastPan = start
                        if (onKnob && selU != null) { kind = 5; target = selU; origin = rectOf(selU!!) }
                        else if (cornerIdx >= 0 && selU != null) { kind = 1; target = selU; origin = rectOf(selU!!) }
                        else {
                            val hit = if (toolU == Tool.Move) hitBody(start) else null
                            if (hit != null) { kind = 2; target = hit; origin = rectOf(hit); onSelU(hit) }
                            else if (toolU != Tool.Move && toolU != Tool.MagicRoof && toolU != Tool.MagicObject) kind = 3
                            else kind = 4
                        }
                    }
                    if (moved) {
                        val cx = x0.wx(c.position.x); val cy = x0.wy(c.position.y)
                        when (kind) {
                            1 -> {
                                val s = target!!; val o = origin!!
                                val opp = corners(o)[(cornerIdx + 2) % 4]
                                val sn = snapTo(cx, cy, s); var nx = sn.first; var ny = sn.second
                                val ec = cos(Math.toRadians(o.rot)); val es = sin(Math.toRadians(o.rot))
                                var w = abs((nx - opp.first) * ec + (ny - opp.second) * es)
                                var d = abs(-(nx - opp.first) * es + (ny - opp.second) * ec)
                                if (s.obstacle && obsU.getOrNull(s.index)?.shape == "round") { val m = max(w, d); w = m; d = m }
                                w = max(w, minSide(s)); d = max(d, minSide(s))
                                // the new centre is halfway between the fixed corner and the dragged one (along the box's own axes)
                                val sx = if ((nx - opp.first) * ec + (ny - opp.second) * es >= 0) 1.0 else -1.0
                                val sy = if (-(nx - opp.first) * es + (ny - opp.second) * ec >= 0) 1.0 else -1.0
                                val ccx = opp.first + (sx * w * ec - sy * d * es) / 2
                                val ccy = opp.second + (sx * w * es + sy * d * ec) / 2
                                applyRect(s, WRect(snap(ccx - w / 2), snap(ccy - d / 2), w, d, o.rot))
                            }
                            2 -> {
                                val s = target!!; val o = origin!!
                                val moved0 = WRect(snap(o.x + (cx - startW.first)), snap(o.y + (cy - startW.second)), o.w, o.d, o.rot)
                                applyRect(s, snapMove(moved0, s))
                            }
                            3 -> {
                                val s0 = snapTo(startW.first, startW.second, null); val a = s0.first; val b = s0.second
                                val e0 = snapTo(cx, cy, null)
                                draft = WRect(min(a, e0.first), min(b, e0.second), abs(e0.first - a), abs(e0.second - b))
                            }
                            4 -> { pan += c.position - lastPan; lastPan = c.position }
                            5 -> {
                                val s = target!!; val o = origin!!
                                var deg = Math.toDegrees(atan2(cy - o.cy, cx - o.cx)) - 90.0
                                deg = Math.round(deg).toDouble()
                                val near = Math.round(deg / 90.0) * 90.0
                                if (abs(deg - near) <= 2.0) deg = near            // sticks to square-on
                                while (deg > 180) deg -= 360
                                while (deg <= -180) deg += 360
                                applyRect(s, WRect(o.x, o.y, o.w, o.d, deg))
                            }
                        }
                    }
                    if (moved && (kind == 1 || kind == 3 || kind == 5)) finger = c.position
                    if (c.positionChanged()) c.consume()
                }
                finger = null; snapAt = null

                if (!moved && !multi) {
                    if (toolU == Tool.MagicRoof || toolU == Tool.MagicObject) onMagicU(startW.first, startW.second)
                    else onSelU(hitBody(start))
                }
                val d = draft
                if (d != null) {
                    val lim = if (toolU == Tool.DrawRoof) 1.0 else 0.5
                    if (d.w >= lim && d.d >= lim) {
                        when (toolU) {
                            Tool.DrawRoof -> {
                                onPartsU(partsU + Part("Roof ${partsU.size + 1}", d.x, d.y, d.w, d.d))
                                onSelU(Sel(false, partsU.size))
                            }
                            Tool.DrawWalkway -> {
                                val n = obsU.count { it.isWalkway } + 1
                                onObsU(obsU + Obstacle("Walkway $n", "rect", d.x, d.y, d.w, d.d, 0.05))
                                onSelU(Sel(true, obsU.size))
                            }
                            else -> {
                                val n = obsU.count { !it.isWalkway } + 1
                                onObsU(obsU + Obstacle("Obstacle $n", "rect", d.x, d.y, d.w, d.d, 2.0))
                                onSelU(Sel(true, obsU.size))
                            }
                        }
                        onDrawnU()
                    }
                    draft = null
                }
            }
        },
    ) {
        val x = xf
        if (map == null) {
            val step = when { x.s > 40 -> 1.0; x.s > 12 -> 5.0; else -> 10.0 }
            var gx = Math.floor((x.wx(0f)) / step) * step
            while (x.px(gx) <= size.width) { drawLine(grid, Offset(x.px(gx), 0f), Offset(x.px(gx), size.height), 1f); gx += step }
            var gy = Math.floor(x.wy(size.height) / step) * step
            while (x.py(gy) >= 0f) { drawLine(grid, Offset(0f, x.py(gy)), Offset(size.width, x.py(gy)), 1f); gy += step }
        } else {
            val v = map.view
            val dstW = (v.widthM * x.s).toInt().coerceAtLeast(1); val dstH = (v.heightM * x.s).toInt().coerceAtLeast(1)
            drawImage(
                map.image, IntOffset.Zero, IntSize(v.widthPx, v.heightPx),
                IntOffset(x.px(v.leftM).toInt(), x.py(v.topM).toInt()), IntSize(dstW, dstH),
                alpha = mapFade.value, filterQuality = FilterQuality.Medium,
            )
            val o = Offset(x.px(0.0), x.py(0.0))
            drawCircle(Color.White, 9f, o); drawCircle(Palette.Sky, 6f, o)
        }

        val onMap = map != null
        val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
        val label = TextStyle(color = if (onMap) Color.White else labelColor, fontSize = 11.sp, shadow = if (onMap) Shadow(Color.Black, Offset.Zero, 5f) else null)

        fun poly(r: WRect): Path = Path().apply {
            corners(r).forEachIndexed { i, c -> if (i == 0) moveTo(x.px(c.first), x.py(c.second)) else lineTo(x.px(c.first), x.py(c.second)) }
            close()
        }

        parts.forEachIndexed { i, part ->
            val on = sel == Sel(false, i)
            val r = part.rect(); val pth = poly(r)
            drawPath(pth, Palette.Sun.copy(alpha = if (on) 0.32f else 0.2f))
            drawPath(pth, Palette.Sun, style = if (on) Stroke(5f) else Stroke(3f, pathEffect = dash))
            val tl = corners(r)[3].let { Offset(x.px(it.first), x.py(it.second)) }
            drawText(measurer, part.name, tl + Offset(8f, 6f), label)
            if (on) {
                val rot = if (part.kind == "flush" || part.rot == 0.0) "" else "  ·  turned %.0f°".format(part.rot)
                drawText(measurer, "%.1f × %.1f m%s".format(part.w, part.d, rot), tl + Offset(8f, 24f), label)
                handles(x, r, turn = part.kind != "flush")
            }
        }

        // modules, revealed table by table, cell by cell
        if (result != null && cellCount > 0) {
            val shown = reveal.value * cellCount
            var n = 0
            result.tables.forEach { t ->
                t.cells.forEach { c ->
                    val k = n++
                    if (k < shown) {
                        val a = (shown - k).coerceIn(0f, 1f)
                        val path = Path().apply {
                            c.forEachIndexed { i, q -> if (i == 0) moveTo(x.px(q.x), x.py(q.y)) else lineTo(x.px(q.x), x.py(q.y)) }
                            close()
                        }
                        drawPath(path, Palette.Sky.copy(alpha = 0.78f * a))
                        drawPath(path, Color.White.copy(alpha = 0.55f * a), style = Stroke(width = 1.4f))
                    }
                }
            }
        }

        obstacles.forEachIndexed { i, o ->
            val on = sel == Sel(true, i)
            val r = o.rect()
            val base = if (o.isWalkway) Palette.Good else Palette.Bad
            if (o.shape == "round") {
                val rad = (o.w / 2 * x.s).toFloat(); val c = Offset(x.px(o.x + o.w / 2), x.py(o.y + o.w / 2))
                drawCircle(base.copy(alpha = if (on) 0.5f else 0.35f), rad, c)
                drawCircle(base, rad, c, style = Stroke(if (on) 5f else 3f))
            } else {
                val tl = Offset(x.px(o.x), x.py(o.y + o.d)); val sz = Size((o.w * x.s).toFloat(), (o.d * x.s).toFloat())
                drawRect(base.copy(alpha = if (on) 0.5f else 0.35f), tl, sz)
                drawRect(base, tl, sz, style = Stroke(if (on) 5f else 3f))
            }
            drawText(measurer, o.name, Offset(x.px(r.x) + 6f, x.py(r.y + r.d) + 4f), label)
            if (on) handles(x, r, turn = false)
        }

        draft?.let { d ->
            val tl = Offset(x.px(d.x), x.py(d.y + d.d)); val sz = Size((d.w * x.s).toFloat(), (d.d * x.s).toFloat())
            val c = when (tool) { Tool.DrawObstacle -> Palette.Bad; Tool.DrawWalkway -> Palette.Good; else -> Palette.Sun }
            drawRect(c.copy(alpha = 0.3f), tl, sz); drawRect(c, tl, sz, style = Stroke(4f))
            drawText(measurer, "%.1f × %.1f m".format(d.w, d.d), tl + Offset(8f, 6f), label)
        }

        snapAt?.let { (sx, sy) ->
            val o = Offset(x.px(sx), x.py(sy))
            drawCircle(Palette.Good, 14.dp.toPx() * 0.7f, o, style = Stroke(3f)); drawCircle(Palette.Good, 4.dp.toPx(), o)
        }
        // a loupe while a corner is dragged or a box drawn, so the edge can be placed on the picture exactly
        val f = finger
        if (f != null && map != null) {
            val lr = 46.dp.toPx(); val pad = 14.dp.toPx()
            val lc = Offset(if (f.x > size.width / 2) lr + pad else size.width - lr - pad, lr + pad)
            val v = map.view
            val dstW = (v.widthM * x.s).toInt().coerceAtLeast(1); val dstH = (v.heightM * x.s).toInt().coerceAtLeast(1)
            val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(lc, lr)) }
            clipPath(circle) {
                drawRect(Color.Black, lc - Offset(lr, lr), Size(2 * lr, 2 * lr))
                withTransform({ scale(3f, 3f, lc); translate(lc.x - f.x, lc.y - f.y) }) {
                    drawImage(
                        map.image, IntOffset.Zero, IntSize(v.widthPx, v.heightPx),
                        IntOffset(x.px(v.leftM).toInt(), x.py(v.topM).toInt()), IntSize(dstW, dstH), filterQuality = FilterQuality.Medium,
                    )
                }
            }
            drawCircle(Color.White, lr, lc, style = Stroke(4f))
            drawLine(Palette.Sun, lc - Offset(lr * 0.4f, 0f), lc + Offset(lr * 0.4f, 0f), 2f)
            drawLine(Palette.Sun, lc - Offset(0f, lr * 0.4f), lc + Offset(0f, lr * 0.4f), 2f)
        }
        val barM = listOf(1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0).firstOrNull { it * x.s >= 60.dp.toPx() } ?: 100.0
        val bx = 18.dp.toPx(); val by = size.height - 18.dp.toPx()
        drawLine(if (onMap) Color.White else labelColor, Offset(bx, by), Offset(bx + (barM * x.s).toFloat(), by), 5f)
        drawText(measurer, "${barM.toInt()} m", Offset(bx, by - 20.dp.toPx()), label)
        if (onMap && attribution != null) drawText(measurer, attribution, Offset(size.width - 96.dp.toPx(), size.height - 22.dp.toPx()), label)
    }
    com.solarframe.app.ui.RoboCompass(Modifier.align(Alignment.TopEnd).padding(8.dp), 0f, sunAzDeg)
    }
}

private fun DrawScope.handles(x: Xf, r: WRect, turn: Boolean) {
    val cs = corners(r)
    if (turn) {
        val mid = Offset(x.px((cs[2].first + cs[3].first) / 2), x.py((cs[2].second + cs[3].second) / 2))
        val ctr = Offset(x.px(r.cx), x.py(r.cy))
        val v = mid - ctr; val l = v.getDistance().coerceAtLeast(1f)
        val knob = mid + v * (34.dp.toPx() / l)
        drawLine(Color.White, mid, knob, 3f)
        drawCircle(Color.White, 13.dp.toPx() * 0.6f, knob)
        drawCircle(Palette.Sky, 13.dp.toPx() * 0.42f, knob)
    }
    cs.forEach { (cx, cy) ->
        val o = Offset(x.px(cx), x.py(cy))
        drawCircle(Color.White, 14.dp.toPx() * 0.55f, o)
        drawCircle(Palette.Sun, 14.dp.toPx() * 0.4f, o)
    }
}
