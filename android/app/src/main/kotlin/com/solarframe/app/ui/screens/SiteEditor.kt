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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class Tool { Move, DrawRoof, DrawObstacle }

/** The roof area or obstacle currently selected in the editor. */
data class Sel(val obstacle: Boolean, val index: Int)

private class WRect(val x: Double, val y: Double, val w: Double, val d: Double)

private fun Part.rect() = WRect(x, y, w, d)
private fun Obstacle.rect() = WRect(x, y, if (shape == "round") w else w, if (shape == "round") w else d)
private fun snap(v: Double) = Math.round(v * 10.0) / 10.0
private fun corners(r: WRect) = listOf(r.x to r.y, r.x + r.w to r.y, r.x + r.w to r.y + r.d, r.x to r.y + r.d)

/** The mapping between roof-sheet metres and screen pixels for the current zoom and pan. */
private class Xf(val s: Float, val cx: Float, val cy: Float, val mx: Double, val my: Double) {
    fun px(x: Double) = cx + ((x - mx) * s).toFloat()
    fun py(y: Double) = cy - ((y - my) * s).toFloat()
    fun wx(p: Float) = mx + (p - cx) / s
    fun wy(p: Float) = my - (p - cy) / s
}

private fun fitBounds(parts: List<Part>, obstacles: List<Obstacle>): DoubleArray {
    val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
    parts.forEach { xs += it.x; xs += it.x + it.w; ys += it.y; ys += it.y + it.d }
    obstacles.forEach { val r = it.rect(); xs += r.x; xs += r.x + r.w; ys += r.y; ys += r.y + r.d }
    var x0 = xs.minOrNull() ?: -8.0; var x1 = xs.maxOrNull() ?: 8.0
    var y0 = ys.minOrNull() ?: -8.0; var y1 = ys.maxOrNull() ?: 8.0
    x0 -= 6; x1 += 6; y0 -= 6; y1 += 6
    if (x1 - x0 < 30) { val m = (x0 + x1) / 2; x0 = m - 15; x1 = m + 15 }
    if (y1 - y0 < 30) { val m = (y0 + y1) / 2; y0 = m - 15; y1 = m + 15 }
    return doubleArrayOf(x0, x1, y0, y1)
}

/**
 * The roof plan on top of the satellite picture. One finger on a shape moves it, one finger on a corner dot resizes it,
 * one finger on empty ground pans (or draws, when a draw tool is chosen), two fingers pinch-zoom.
 */
@Composable
fun SiteEditor(
    parts: List<Part>, obstacles: List<Obstacle>, result: DesignResult?, map: SiteMapState?,
    tool: Tool, sel: Sel?, onSel: (Sel?) -> Unit,
    onParts: (List<Part>) -> Unit, onObstacles: (List<Obstacle>) -> Unit, onDrawn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val partsU by rememberUpdatedState(parts)
    val obsU by rememberUpdatedState(obstacles)
    val toolU by rememberUpdatedState(tool)
    val selU by rememberUpdatedState(sel)
    val onSelU by rememberUpdatedState(onSel)
    val onPartsU by rememberUpdatedState(onParts)
    val onObsU by rememberUpdatedState(onObstacles)
    val onDrawnU by rememberUpdatedState(onDrawn)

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

    Canvas(
        modifier.onSizeChanged { boxSize = it }.clipToBounds().background(bg).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val slop = viewConfiguration.touchSlop
                val handleR = 30.dp.toPx()
                val x0 = xfU
                val start = down.position
                val startW = x0.wx(start.x) to x0.wy(start.y)

                fun rectOf(s: Sel): WRect? = if (s.obstacle) obsU.getOrNull(s.index)?.rect() else partsU.getOrNull(s.index)?.rect()
                fun applyRect(s: Sel, r: WRect) {
                    if (s.obstacle) onObsU(obsU.mapIndexed { i, o ->
                        if (i != s.index) o else o.copy(x = r.x, y = r.y, w = r.w, d = if (o.shape == "round") r.w else r.d)
                    }) else onPartsU(partsU.mapIndexed { i, p -> if (i != s.index) p else p.copy(x = r.x, y = r.y, w = r.w, d = r.d) })
                }
                fun hitBody(px: Offset): Sel? {
                    val x = x0.wx(px.x); val y = x0.wy(px.y)
                    fun inside(r: WRect) = x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.d
                    selU?.let { s -> rectOf(s)?.let { if (inside(it)) return s } }
                    for (i in obsU.indices.reversed()) if (inside(obsU[i].rect())) return Sel(true, i)
                    for (i in partsU.indices.reversed()) if (inside(partsU[i].rect())) return Sel(false, i)
                    return null
                }

                // which corner dot of the selected shape is under the finger
                var cornerIdx = -1
                selU?.let { s ->
                    rectOf(s)?.let { r ->
                        corners(r).forEachIndexed { i, c ->
                            val d = Offset(x0.px(c.first), x0.py(c.second)) - start
                            if (d.getDistance() <= handleR && cornerIdx < 0) cornerIdx = i
                        }
                    }
                }

                var moved = false; var multi = false
                var kind = 0 // 1 resize, 2 move, 3 draw, 4 pan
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
                        if (cornerIdx >= 0 && selU != null) { kind = 1; target = selU; origin = rectOf(selU!!) }
                        else {
                            val hit = if (toolU == Tool.Move) hitBody(start) else null
                            if (hit != null) { kind = 2; target = hit; origin = rectOf(hit); onSelU(hit) }
                            else if (toolU != Tool.Move) kind = 3
                            else kind = 4
                        }
                    }
                    if (moved) {
                        val cx = x0.wx(c.position.x); val cy = x0.wy(c.position.y)
                        when (kind) {
                            1 -> {
                                val s = target!!; val o = origin!!
                                val cs = corners(o); val opp = cs[(cornerIdx + 2) % 4]
                                var nx = snap(cx); var ny = snap(cy)
                                if (s.obstacle && obsU.getOrNull(s.index)?.shape == "round") {
                                    val side = max(abs(nx - opp.first), abs(ny - opp.second))
                                    nx = opp.first + (if (nx >= opp.first) side else -side)
                                    ny = opp.second + (if (ny >= opp.second) side else -side)
                                }
                                val l = min(nx, opp.first); val b = min(ny, opp.second)
                                val w = max(abs(nx - opp.first), 1.0); val d = max(abs(ny - opp.second), 1.0)
                                applyRect(s, WRect(if (nx < opp.first) opp.first - w else l, if (ny < opp.second) opp.second - d else b, w, d))
                            }
                            2 -> {
                                val s = target!!; val o = origin!!
                                applyRect(s, WRect(snap(o.x + (cx - startW.first)), snap(o.y + (cy - startW.second)), o.w, o.d))
                            }
                            3 -> {
                                val a = snap(startW.first); val b = snap(startW.second)
                                draft = WRect(min(a, snap(cx)), min(b, snap(cy)), abs(snap(cx) - a), abs(snap(cy) - b))
                            }
                            4 -> { pan += c.position - lastPan; lastPan = c.position }
                        }
                    }
                    if (c.positionChanged()) c.consume()
                }

                if (!moved && !multi) onSelU(hitBody(start))
                val d = draft
                if (d != null) {
                    if (d.w >= 1.0 && d.d >= 1.0) {
                        if (toolU == Tool.DrawRoof) {
                            onPartsU(partsU + Part("Roof ${partsU.size + 1}", d.x, d.y, d.w, d.d))
                            onSelU(Sel(false, partsU.size))
                        } else {
                            onObsU(obsU + Obstacle("Obstacle ${obsU.size + 1}", "rect", d.x, d.y, d.w, d.d, 2.0))
                            onSelU(Sel(true, obsU.size))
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
            var gy = Math.floor(x.wy(size.height.toFloat()) / step) * step
            while (x.py(gy) >= 0f) { drawLine(grid, Offset(0f, x.py(gy)), Offset(size.width, x.py(gy)), 1f); gy += step }
        } else {
            val v = map.view
            val dstW = (v.widthM * x.s).toInt().coerceAtLeast(1); val dstH = (v.heightM * x.s).toInt().coerceAtLeast(1)
            drawImage(
                map.image, IntOffset.Zero, IntSize(v.widthPx, v.heightPx),
                IntOffset(x.px(v.leftM).toInt(), x.py(v.topM).toInt()), IntSize(dstW, dstH),
                alpha = mapFade.value, filterQuality = FilterQuality.Medium,
            )
            // the survey point (the live location)
            val o = Offset(x.px(0.0), x.py(0.0))
            drawCircle(Color.White, 9f, o); drawCircle(Palette.Sky, 6f, o)
        }

        val onMap = map != null
        val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
        val label = TextStyle(color = if (onMap) Color.White else labelColor, fontSize = 11.sp, shadow = if (onMap) Shadow(Color.Black, Offset.Zero, 5f) else null)

        parts.forEachIndexed { i, part ->
            val on = sel == Sel(false, i)
            val tl = Offset(x.px(part.x), x.py(part.y + part.d)); val sz = Size((part.w * x.s).toFloat(), (part.d * x.s).toFloat())
            drawRect(Palette.Sun.copy(alpha = if (on) 0.32f else 0.2f), tl, sz)
            drawRect(Palette.Sun, tl, sz, style = if (on) Stroke(5f) else Stroke(3f, pathEffect = dash))
            drawText(measurer, part.name, tl + Offset(8f, 6f), label)
            if (on) {
                drawText(measurer, "%.1f × %.1f m".format(part.w, part.d), tl + Offset(8f, 24f), label)
                handles(x, part.rect())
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
            if (o.shape == "round") {
                val rad = (o.w / 2 * x.s).toFloat(); val c = Offset(x.px(o.x + o.w / 2), x.py(o.y + o.w / 2))
                drawCircle(Palette.Bad.copy(alpha = if (on) 0.5f else 0.35f), rad, c)
                drawCircle(Palette.Bad, rad, c, style = Stroke(if (on) 5f else 3f))
            } else {
                val tl = Offset(x.px(o.x), x.py(o.y + o.d)); val sz = Size((o.w * x.s).toFloat(), (o.d * x.s).toFloat())
                drawRect(Palette.Bad.copy(alpha = if (on) 0.5f else 0.35f), tl, sz)
                drawRect(Palette.Bad, tl, sz, style = Stroke(if (on) 5f else 3f))
            }
            drawText(measurer, o.name, Offset(x.px(r.x) + 6f, x.py(r.y + r.d) + 4f), label)
            if (on) handles(x, r)
        }

        draft?.let { d ->
            val tl = Offset(x.px(d.x), x.py(d.y + d.d)); val sz = Size((d.w * x.s).toFloat(), (d.d * x.s).toFloat())
            val c = if (tool == Tool.DrawObstacle) Palette.Bad else Palette.Sun
            drawRect(c.copy(alpha = 0.3f), tl, sz); drawRect(c, tl, sz, style = Stroke(4f))
            drawText(measurer, "%.1f × %.1f m".format(d.w, d.d), tl + Offset(8f, 6f), label)
        }

        drawText(measurer, "N ↑", Offset(size.width - 44.dp.toPx(), 8f), label)
        val barM = listOf(1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0).firstOrNull { it * x.s >= 60.dp.toPx() } ?: 100.0
        val bx = 18.dp.toPx(); val by = size.height - 18.dp.toPx()
        drawLine(if (onMap) Color.White else labelColor, Offset(bx, by), Offset(bx + (barM * x.s).toFloat(), by), 5f)
        drawText(measurer, "${barM.toInt()} m", Offset(bx, by - 20.dp.toPx()), label)
        if (onMap) drawText(measurer, "Imagery © Esri", Offset(size.width - 96.dp.toPx(), size.height - 22.dp.toPx()), label)
    }
}

private fun DrawScope.handles(x: Xf, r: WRect) {
    corners(r).forEach { (cx, cy) ->
        val o = Offset(x.px(cx), x.py(cy))
        drawCircle(Color.White, 14.dp.toPx() * 0.55f, o)
        drawCircle(Palette.Sun, 14.dp.toPx() * 0.4f, o)
    }
}
