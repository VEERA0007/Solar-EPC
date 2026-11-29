package com.solarframe.app.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * "Magic wand" for the satellite picture or a drawing: tap inside a roof or an object and the region of similar colour
 * around the tap is found, then fitted with the smallest (turned) rectangle. Pure pixel maths, no Android classes.
 */
object Wand {
    /** A fitted box in picture pixels: centre, side lengths along its own axes, and the turn in degrees (anticlockwise on the screen). */
    class Box(val cx: Double, val cy: Double, val w: Double, val h: Double, val turnDeg: Double, val pixels: Int)

    /** argb pixels, width, height, tap position, colour tolerance (about 15 tight, 30 normal, 45 loose). Null when no usable region. */
    fun select(argb: IntArray, w: Int, h: Int, sx: Int, sy: Int, tol: Int): Box? {
        if (sx !in 0 until w || sy !in 0 until h) return null
        val n = w * h
        // soften the picture so roof texture and noise do not break the region
        val r = IntArray(n) { (argb[it] shr 16) and 255 }
        val g = IntArray(n) { (argb[it] shr 8) and 255 }
        val b = IntArray(n) { argb[it] and 255 }
        val rb = blur(r, w, h); val gb = blur(g, w, h); val bb = blur(b, w, h)
        val seed = sy * w + sx
        val t2 = tol * tol
        var mask = BooleanArray(n)
        flood(mask, w, h, seed) { i ->
            val dr = rb[i] - rb[seed]; val dg = gb[i] - gb[seed]; val db = bb[i] - bb[seed]
            dr * dr + dg * dg + db * db <= t2
        }
        // an opening (erode then grow back) cuts thin leaks into roads or neighbours
        mask = dilate(dilate(erode(erode(mask, w, h), w, h), w, h), w, h)
        var s = seed
        if (!mask[s]) s = nearest(mask, w, h, sx, sy, 16) ?: return null
        val only = BooleanArray(n)
        flood(only, w, h, s) { mask[it] }
        var count = 0
        for (v in only) if (v) count++
        if (count < 40 || count > n * 0.55) return null
        val xs = DoubleArray(count); val ys = DoubleArray(count)
        var k = 0
        for (y in 0 until h) for (x in 0 until w) if (only[y * w + x]) { xs[k] = x + 0.5; ys[k] = y + 0.5; k++ }
        return fit(xs, ys)
    }

    /** Smallest-area rectangle around the points, trying every whole degree. Axes are returned so the turn is within -45..45. */
    fun fit(xs: DoubleArray, ys: DoubleArray): Box {
        var best = Double.MAX_VALUE
        var bu0 = 0.0; var bu1 = 0.0; var bv0 = 0.0; var bv1 = 0.0; var bt = 0
        for (t in 0 until 90) {
            val c = cos(Math.toRadians(t.toDouble())); val s = sin(Math.toRadians(t.toDouble()))
            var u0 = Double.MAX_VALUE; var u1 = -Double.MAX_VALUE; var v0 = Double.MAX_VALUE; var v1 = -Double.MAX_VALUE
            for (i in xs.indices) {
                val u = xs[i] * c + ys[i] * s; val v = -xs[i] * s + ys[i] * c
                if (u < u0) u0 = u; if (u > u1) u1 = u; if (v < v0) v0 = v; if (v > v1) v1 = v
            }
            val a = (u1 - u0) * (v1 - v0)
            if (a < best) { best = a; bu0 = u0; bu1 = u1; bv0 = v0; bv1 = v1; bt = t }
        }
        val c = cos(Math.toRadians(bt.toDouble())); val s = sin(Math.toRadians(bt.toDouble()))
        val cu = (bu0 + bu1) / 2; val cv = (bv0 + bv1) / 2
        val cx = cu * c - cv * s; val cy = cu * s + cv * c
        var w = bu1 - bu0; var h = bv1 - bv0
        // picture y points down, so an axis angle t clockwise on the picture is a turn of -t on a north-up sheet; report the screen turn
        var turn = bt.toDouble()
        if (turn > 45) { turn -= 90; val tmp = w; w = h; h = tmp }
        return Box(cx, cy, w, h, turn, xs.size)
    }

    private fun blur(a: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(a.size)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0; var n = 0
            for (dy in -2..2) { val yy = y + dy; if (yy < 0 || yy >= h) continue
                for (dx in -2..2) { val xx = x + dx; if (xx < 0 || xx >= w) continue; s += a[yy * w + xx]; n++ } }
            out[y * w + x] = s / n
        }
        return out
    }

    private inline fun flood(mask: BooleanArray, w: Int, h: Int, seed: Int, ok: (Int) -> Boolean) {
        val stack = IntArray(w * h); var sp = 0
        if (!ok(seed)) return
        mask[seed] = true; stack[sp++] = seed
        while (sp > 0) {
            val p = stack[--sp]; val x = p % w; val y = p / w
            if (x > 0 && !mask[p - 1] && ok(p - 1)) { mask[p - 1] = true; stack[sp++] = p - 1 }
            if (x < w - 1 && !mask[p + 1] && ok(p + 1)) { mask[p + 1] = true; stack[sp++] = p + 1 }
            if (y > 0 && !mask[p - w] && ok(p - w)) { mask[p - w] = true; stack[sp++] = p - w }
            if (y < h - 1 && !mask[p + w] && ok(p + w)) { mask[p + w] = true; stack[sp++] = p + w }
        }
    }

    private fun erode(m: BooleanArray, w: Int, h: Int): BooleanArray {
        val o = BooleanArray(m.size)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val p = y * w + x
            o[p] = m[p] && m[p - 1] && m[p + 1] && m[p - w] && m[p + w]
        }
        return o
    }

    private fun dilate(m: BooleanArray, w: Int, h: Int): BooleanArray {
        val o = BooleanArray(m.size)
        for (y in 0 until h) for (x in 0 until w) {
            val p = y * w + x
            o[p] = m[p] || (x > 0 && m[p - 1]) || (x < w - 1 && m[p + 1]) || (y > 0 && m[p - w]) || (y < h - 1 && m[p + w])
        }
        return o
    }

    private fun nearest(m: BooleanArray, w: Int, h: Int, sx: Int, sy: Int, radius: Int): Int? {
        var best: Int? = null; var bd = Double.MAX_VALUE
        for (y in maxOf(0, sy - radius)..minOf(h - 1, sy + radius)) for (x in maxOf(0, sx - radius)..minOf(w - 1, sx + radius)) {
            if (m[y * w + x]) { val d = hypot((x - sx).toDouble(), (y - sy).toDouble()); if (d < bd) { bd = d; best = y * w + x } }
        }
        return best
    }
}
