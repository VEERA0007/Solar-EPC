package com.solarframe.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.math.max

/** The satellite picture of the site and where it sits on the ground. */
class SiteMapState(val image: ImageBitmap, val view: MapView)

class SiteException(message: String) : Exception(message)

object SiteTools {
    /** Real-time position: the first GPS or network fix, or the last known one if nothing arrives in time. Needs the location permission. */
    @SuppressLint("MissingPermission")
    suspend fun currentLocation(ctx: Context, timeoutMs: Long = 20_000): Location? {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        val fresh = if (providers.isEmpty()) null else withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Location> { cont ->
                val listeners = ArrayList<LocationListener>()
                fun stop() { listeners.forEach { runCatching { lm.removeUpdates(it) } } }
                providers.forEach { prov ->
                    val l = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (cont.isActive) { stop(); cont.resume(location) }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    listeners += l
                    runCatching { lm.requestLocationUpdates(prov, 0L, 0f, l, Looper.getMainLooper()) }
                }
                cont.invokeOnCancellation { stop() }
            }
        }
        if (fresh != null) return fresh
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /** Downloads the 3 x 3 satellite tiles around the point and stitches them into one north-up picture. */
    suspend fun captureMap(lat: Double, lon: Double, zoom: Int): Pair<Bitmap, MapView> = withContext(Dispatchers.IO) {
        val g = Geo.grid(lat, lon, zoom)
        val out = Bitmap.createBitmap(Geo.TILE * 3, Geo.TILE * 3, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val tiles = coroutineScope {
            (0 until 9).map { k ->
                async {
                    val dx = k % 3; val dy = k / 3
                    Triple(dx, dy, fetchTile(zoom, g.x0 + dx, g.y0 + dy))
                }
            }.awaitAll()
        }
        var ok = 0
        for ((dx, dy, bmp) in tiles) {
            if (bmp != null) { canvas.drawBitmap(bmp, (dx * Geo.TILE).toFloat(), (dy * Geo.TILE).toFloat(), null); ok++ }
        }
        if (ok == 0) throw SiteException("Could not download the satellite picture. Check the internet connection and try again.")
        out to g.view
    }

    private fun fetchTile(z: Int, x: Int, y: Int): Bitmap? = runCatching {
        val c = URL("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x")
            .openConnection() as HttpURLConnection
        c.connectTimeout = 12_000; c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "SolarFrame/1.0 (Android)")
        try {
            if (c.responseCode != 200) null else c.inputStream.use { BitmapFactory.decodeStream(it) }
        } finally { c.disconnect() }
    }.getOrNull()

    /** Reads a picture the user chose (a drawing, a plan, a photo), shrunk so its longest side is at most [maxSide] pixels. */
    suspend fun readImage(ctx: Context, uri: Uri, maxSide: Int = 2400): Bitmap = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) throw SiteException("Could not open that picture.")
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw SiteException("Could not open that picture.")
        val longest = max(raw.width, raw.height)
        if (longest <= maxSide) raw else {
            val k = maxSide.toFloat() / longest
            Bitmap.createScaledBitmap(raw, (raw.width * k).toInt().coerceAtLeast(1), (raw.height * k).toInt().coerceAtLeast(1), true)
        }
    }

    /** Pulls [count] evenly spaced still frames out of a video the user picked and saves them as pictures in the app's own folder. */
    suspend fun extractFrames(ctx: Context, uri: Uri, count: Int = 8): List<Bitmap> = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            val durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val frames = ArrayList<Bitmap>()
            for (i in 0 until count) {
                val t = if (durMs > 0) (durMs * (i + 0.5) / count * 1000).toLong() else 0L
                val raw = r.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
                val scale = 1600f / raw.width
                val bmp = if (scale < 1f) Bitmap.createScaledBitmap(raw, 1600, (raw.height * scale).toInt().coerceAtLeast(1), true) else raw
                frames += bmp
            }
            if (frames.isEmpty()) throw SiteException("Could not read any picture from that video.")
            frames
        } catch (e: SiteException) { throw e } catch (e: Exception) {
            throw SiteException("Could not open that video file.")
        } finally { runCatching { r.release() } }
    }
}

/** What the app remembers about the site between launches: the satellite picture and the 360° video frames. */
class SiteFiles(private val ctx: Context) {
    private val dir get() = File(ctx.filesDir, "site").apply { mkdirs() }
    private val mapJpg get() = File(dir, "map.jpg")
    private val mapMeta get() = File(dir, "map.json")
    private val framesDir get() = File(dir, "frames").apply { mkdirs() }

    fun saveMap(bmp: Bitmap, v: MapView) {
        mapJpg.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        mapMeta.writeText(JSONObject().apply {
            put("zoom", v.zoom); put("lat", v.lat); put("lon", v.lon); put("w", v.widthPx); put("h", v.heightPx)
            put("ox", v.originPx); put("oy", v.originPy); put("mpp", v.mpp)
        }.toString())
    }

    fun loadMap(): SiteMapState? = runCatching {
        if (!mapJpg.exists() || !mapMeta.exists()) return null
        val o = JSONObject(mapMeta.readText())
        val bmp = BitmapFactory.decodeFile(mapJpg.path) ?: return null
        SiteMapState(
            bmp.asImageBitmap(),
            MapView(o.getInt("zoom"), o.getDouble("lat"), o.getDouble("lon"), o.getInt("w"), o.getInt("h"),
                o.getDouble("ox"), o.getDouble("oy"), o.getDouble("mpp")),
        )
    }.getOrNull()

    fun clearMap() { mapJpg.delete(); mapMeta.delete() }

    private val drawJpg get() = File(dir, "drawing.jpg")
    private val drawMeta get() = File(dir, "drawing.json")

    /** The site drawing the user uploaded, with its scale (metres per picture pixel) set by the user. The picture is centred on the survey origin. */
    fun saveDrawing(bmp: Bitmap, mpp: Double) {
        drawJpg.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        drawMeta.writeText(JSONObject().apply { put("mpp", mpp); put("w", bmp.width); put("h", bmp.height) }.toString())
    }

    fun loadDrawing(lat: Double, lon: Double): SiteMapState? = runCatching {
        if (!drawJpg.exists() || !drawMeta.exists()) return null
        val o = JSONObject(drawMeta.readText())
        val bmp = BitmapFactory.decodeFile(drawJpg.path) ?: return null
        SiteMapState(bmp.asImageBitmap(), MapView(0, lat, lon, bmp.width, bmp.height, bmp.width / 2.0, bmp.height / 2.0, o.getDouble("mpp")))
    }.getOrNull()

    fun clearDrawing() { drawJpg.delete(); drawMeta.delete() }

    fun saveFrames(frames: List<Bitmap>) {
        framesDir.listFiles()?.forEach { it.delete() }
        frames.forEachIndexed { i, b -> File(framesDir, "f%02d.jpg".format(i)).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
    }

    fun loadFrames(): List<ImageBitmap> =
        (framesDir.listFiles()?.filter { it.extension == "jpg" }?.sortedBy { it.name } ?: emptyList())
            .mapNotNull { runCatching { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }.getOrNull() }
}
