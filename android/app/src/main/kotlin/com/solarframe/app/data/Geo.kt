package com.solarframe.app.data

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Where a stitched satellite picture sits on the ground. The picture is north-up, so its pixels map straight onto the
 * roof sheet (x east, y north, metres) with the survey point at (0, 0).
 */
data class MapView(
    val zoom: Int, val lat: Double, val lon: Double,
    val widthPx: Int, val heightPx: Int,
    /** pixel of the survey point inside the picture */
    val originPx: Double, val originPy: Double,
    /** metres on the ground per picture pixel */
    val mpp: Double,
) {
    /** sheet metres of a picture pixel */
    fun worldX(px: Double) = (px - originPx) * mpp
    fun worldY(py: Double) = -(py - originPy) * mpp
    val leftM get() = worldX(0.0)
    val topM get() = worldY(0.0)
    val widthM get() = widthPx * mpp
    val heightM get() = heightPx * mpp
}

object Geo {
    const val TILE = 256

    fun metersPerPixel(lat: Double, zoom: Int): Double = 156543.03392 * cos(Math.toRadians(lat)) / (1L shl zoom).toDouble()

    fun tileX(lon: Double, zoom: Int): Double = (lon + 180.0) / 360.0 * (1L shl zoom).toDouble()

    fun tileY(lat: Double, zoom: Int): Double {
        val r = Math.toRadians(lat)
        return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * (1L shl zoom).toDouble()
    }

    /** A 3 x 3 block of tiles around the point, and where the point lands in the stitched picture. */
    data class Grid(val x0: Int, val y0: Int, val view: MapView)

    fun grid(lat: Double, lon: Double, zoom: Int): Grid {
        val tx = tileX(lon, zoom); val ty = tileY(lat, zoom)
        val x0 = floor(tx).toInt() - 1; val y0 = floor(ty).toInt() - 1
        val view = MapView(
            zoom, lat, lon, TILE * 3, TILE * 3,
            (tx - x0) * TILE, (ty - y0) * TILE, metersPerPixel(lat, zoom),
        )
        return Grid(x0, y0, view)
    }

    /**
     * Looks around inside an equirectangular 360° frame. [src] is ARGB pixels (sw x sh); yaw turns left/right, pitch
     * up/down, fov is the horizontal field of view, all in degrees. Returns ARGB pixels (ow x oh).
     */
    fun lookAround(src: IntArray, sw: Int, sh: Int, yawDeg: Double, pitchDeg: Double, fovDeg: Double, ow: Int, oh: Int): IntArray {
        val out = IntArray(ow * oh)
        val f = (ow / 2.0) / tan(Math.toRadians(fovDeg) / 2.0)
        val cp = cos(Math.toRadians(pitchDeg)); val sp = sin(Math.toRadians(pitchDeg))
        val cy = cos(Math.toRadians(yawDeg)); val sy = sin(Math.toRadians(yawDeg))
        for (j in 0 until oh) {
            val y = -(j + 0.5 - oh / 2.0)
            val y1 = y * cp + f * sp
            val z1 = -y * sp + f * cp
            for (i in 0 until ow) {
                val x = i + 0.5 - ow / 2.0
                val x2 = x * cy + z1 * sy
                val z2 = -x * sy + z1 * cy
                val lon = atan2(x2, z2)
                val lat = asin((y1 / sqrt(x2 * x2 + y1 * y1 + z2 * z2)).coerceIn(-1.0, 1.0))
                val u = ((lon / (2 * PI) + 0.5) * sw).toInt().coerceIn(0, sw - 1)
                val v = ((0.5 - lat / PI) * sh).toInt().coerceIn(0, sh - 1)
                out[j * ow + i] = src[v * sw + u]
            }
        }
        return out
    }
}
