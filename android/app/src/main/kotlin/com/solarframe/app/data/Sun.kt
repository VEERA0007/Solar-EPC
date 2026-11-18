package com.solarframe.app.data

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Where the sun is, and what it does to a point on the roof. Sheet frame: x east, y north, z up, metres. */
object Sun {
    /** Direction towards the sun plus its angles (degrees; azimuth clockwise from north). */
    data class Pos(val altDeg: Double, val azDeg: Double, val dx: Double, val dy: Double, val dz: Double) {
        val up: Boolean get() = altDeg > 0.5
    }

    /** [solarHour] is local solar time (12 = sun due south or north of the observer). */
    fun position(latDeg: Double, dayOfYear: Int, solarHour: Double): Pos {
        val phi = Math.toRadians(latDeg)
        val decl = Math.toRadians(23.45) * sin(2 * PI * (284 + dayOfYear) / 365.0)
        val h = Math.toRadians(15.0 * (solarHour - 12.0))
        val sinAlt = sin(phi) * sin(decl) + cos(phi) * cos(decl) * cos(h)
        val alt = asin(sinAlt.coerceIn(-1.0, 1.0))
        val az = atan2(sin(h), cos(h) * sin(phi) - tan(decl) * cos(phi)) + PI
        return Pos(Math.toDegrees(alt), (Math.toDegrees(az) + 360.0) % 360.0, sin(az) * cos(alt), cos(az) * cos(alt), sinAlt)
    }

    /** The shadow of a point on the horizontal plane at height [z0]. Null when the sun is too low to be useful. */
    fun shadow(p: Pos, x: Double, y: Double, z: Double, z0: Double = 0.0): Pair<Double, Double>? {
        if (p.dz < 0.05) return null
        val k = (z - z0) / p.dz
        return (x - p.dx * k) to (y - p.dy * k)
    }

    /** Convex hull (Andrew's monotone chain), counter-clockwise. */
    fun hull(points: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
        val pts = points.distinct().sortedWith(compareBy({ it.first }, { it.second }))
        if (pts.size < 3) return pts
        fun cross(o: Pair<Double, Double>, a: Pair<Double, Double>, b: Pair<Double, Double>) =
            (a.first - o.first) * (b.second - o.second) - (a.second - o.second) * (b.first - o.first)
        val lo = ArrayList<Pair<Double, Double>>()
        for (p in pts) { while (lo.size >= 2 && cross(lo[lo.size - 2], lo[lo.size - 1], p) <= 0) lo.removeAt(lo.size - 1); lo.add(p) }
        val up = ArrayList<Pair<Double, Double>>()
        for (p in pts.reversed()) { while (up.size >= 2 && cross(up[up.size - 2], up[up.size - 1], p) <= 0) up.removeAt(up.size - 1); up.add(p) }
        lo.removeAt(lo.size - 1); up.removeAt(up.size - 1)
        return lo + up
    }
}
