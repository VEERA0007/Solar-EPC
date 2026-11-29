package com.solarframe.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.solarframe.app.data.Geo
import com.solarframe.app.ui.AppViewModel
import com.solarframe.app.ui.Banner
import com.solarframe.app.ui.CardTitle
import com.solarframe.app.ui.ChipRow
import com.solarframe.app.ui.Kind
import com.solarframe.app.ui.NumberField
import com.solarframe.app.ui.RoboCompass
import com.solarframe.app.ui.PrimaryButton
import com.solarframe.app.ui.ScreenTitle
import com.solarframe.app.ui.SoftButton
import com.solarframe.app.ui.SoftCard
import com.solarframe.app.ui.Stagger
import com.solarframe.app.ui.bounceClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SiteScreen(vm: AppViewModel, onRoof: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val p = vm.project
    val noonAz = remember(p.lat) { com.solarframe.app.data.Sun.position(p.lat, java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR), 12.0).azDeg.toFloat() }
    var viewing by remember { mutableStateOf<ImageBitmap?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) vm.useLiveLocation()
        else vm.reportSiteProblem("Location permission was not given. You can still type the latitude and longitude below.")
    }
    fun locate() {
        val ok = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
        if (ok) vm.useLiveLocation()
        else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    val drawingPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) vm.pickDrawing(uri) }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) vm.importVideo(uri) }

    LazyColumn(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Stagger(0) { ScreenTitle("Your site", "Stand at the site, tap one button, and SolarFrame brings up the satellite view of the roof.") } }

        item {
            Stagger(1) {
                SoftCard {
                    CardTitle("1  Where is the site?", "Uses your phone's real-time GPS. Nothing is sent anywhere except the map request.")
                    PrimaryButton(
                        when { vm.locBusy -> "Finding you…"; vm.mapBusy -> "Getting the satellite picture…"; else -> "Use my live location" },
                        onClick = { locate() }, icon = Icons.Rounded.MyLocation, loading = vm.locBusy || vm.mapBusy,
                    )
                    vm.accuracyM?.let { Text("GPS accuracy about ${it.toInt()} m. Outdoors it is better.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberField("Latitude", p.lat, { v -> vm.edit { it.copy(lat = v) } }, Modifier.weight(1f), "°N", 5)
                        NumberField("Longitude", p.lon, { v -> vm.edit { it.copy(lon = v) } }, Modifier.weight(1f), "°E", 5)
                    }
                    SoftButton("Get the map for these coordinates", onClick = { vm.captureMap(resetShapes = true) }, enabled = !vm.mapBusy && !vm.locBusy)
                    vm.siteProblem?.let { Banner(it, Kind.Bad) }
                }
            }
        }

        item {
            Stagger(2) {
                SoftCard {
                    CardTitle("2  Satellite picture", "North is up. The roof you draw is measured from this picture.")
                    val m = vm.map
                    if (m == null) {
                        Text("No picture yet. Use your live location above.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Box(Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(18.dp))) {
                            Image(m.image, "Satellite picture of the site", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            RoboCompass(Modifier.align(Alignment.TopEnd).padding(8.dp), 0f, noonAz)
                        }
                        Text("Picture covers about ${(m.view.widthM).toInt()} m across. Imagery © Esri.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ChipRow(listOf("Wide", "Normal", "Close"), (m.view.zoom - 18).coerceIn(0, 2)) { i -> vm.captureMap(18 + i) }
                        PrimaryButton("Next: trace the roof", onClick = onRoof, icon = Icons.Rounded.GridView)
                    }
                }
            }
        }

        item {
            Stagger(3) {
                SoftCard {
                    CardTitle("3  Site drawing (optional)", "Upload the measured drawing or sketch of this site. Tell SolarFrame one real length on it and the roof is traced to scale.")
                    val d = vm.drawing
                    if (d != null) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(18.dp)).background(Color.White)) {
                            Image(d.image, "Site drawing", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                            RoboCompass(Modifier.align(Alignment.TopEnd).padding(8.dp), 0f, noonAz)
                        }
                        Text("Scale: 1 pixel = %.3f m, picture covers about %.0f m across.".format(d.view.mpp, d.view.widthM), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SoftButton("Set scale again", onClick = { vm.recalibrateDrawing() }, modifier = Modifier.weight(1f))
                            SoftButton("Remove", onClick = { vm.removeDrawing() }, modifier = Modifier.weight(1f))
                        }
                        PrimaryButton("Trace the roof on the drawing", onClick = { vm.backdrop = 1; onRoof() }, icon = Icons.Rounded.GridView)
                    } else {
                        SoftButton("Choose a drawing picture", onClick = { drawingPicker.launch("image/*") }, icon = Icons.Rounded.Image)
                    }
                    vm.drawingProblem?.let { Banner(it, Kind.Bad) }
                }
            }
        }

        item {
            Stagger(4) {
                SoftCard {
                    CardTitle("4  360° video (optional)", "Pick the video you recorded on the roof. SolarFrame takes pictures from it so you can look around while you draw: tanks, parapets, the lift room.")
                    SoftButton(
                        if (vm.videoBusy) "Reading the video…" else if (vm.frames.isEmpty()) "Choose a 360° video" else "Choose another video",
                        onClick = { videoPicker.launch("video/*") }, icon = Icons.Rounded.Videocam, enabled = !vm.videoBusy,
                    )
                    vm.videoProblem?.let { Banner(it, Kind.Bad) }
                    if (vm.frames.isNotEmpty()) {
                        Text("Tap a picture to look around.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(vm.frames) { _, f ->
                                Image(
                                    f, "Frame from the video", contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(150.dp).height(96.dp).clip(RoundedCornerShape(14.dp)).bounceClick { viewing = f },
                                )
                            }
                        }
                    }
                    Banner("The roof outline itself is traced on the satellite picture. The video is for checking heights and obstacles by eye.", Kind.Info)
                }
            }
        }
    }

    viewing?.let { LookDialog(it) { viewing = null } }
    vm.drawingDraft?.let { CalibrateDialog(it, onCancel = { vm.cancelDrawing() }, onDone = { mpp, n -> vm.calibrateDrawing(mpp, n) }) }
}

/** Tap two points whose real distance is known; the distance in metres gives the drawing's scale. */
@Composable
private fun CalibrateDialog(image: ImageBitmap, onCancel: () -> Unit, onDone: (Double, Double) -> Unit) {
    var north by remember { mutableStateOf(0f) }
    var a by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var b by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var metres by remember { mutableStateOf(10.0) }
    var box by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    // the picture is fitted inside the box; fractions (0..1) of the picture are stored
    val scale = if (box.width > 0) minOf(box.width.toFloat() / image.width, box.height.toFloat() / image.height) else 1f
    val ox = (box.width - image.width * scale) / 2f
    val oy = (box.height - image.height * scale) / 2f
    val pxDist = if (a != null && b != null) kotlin.math.hypot((a!!.x - b!!.x) * image.width.toDouble(), (a!!.y - b!!.y) * image.height.toDouble()) else 0.0
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Set the scale", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                Text("Tap the two ends of a length you know on the drawing (a wall, a dimension line), then type how long it really is.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(
                    Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)
                        .onSizeChanged { box = it }
                        .pointerInput(box, image) {
                            detectTapGestures { t ->
                                val f = androidx.compose.ui.geometry.Offset(
                                    ((t.x - ox) / (image.width * scale)).coerceIn(0f, 1f), ((t.y - oy) / (image.height * scale)).coerceIn(0f, 1f),
                                )
                                if (a == null || b != null) { a = f; b = null } else b = f
                            }
                        },
                ) {
                    Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    RoboCompass(Modifier.align(Alignment.TopEnd).padding(8.dp), north)
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        fun px(f: androidx.compose.ui.geometry.Offset) = androidx.compose.ui.geometry.Offset(ox + f.x * image.width * scale, oy + f.y * image.height * scale)
                        val red = Color(0xFFF43F5E)
                        a?.let { drawCircle(red, 9f, px(it)) }
                        b?.let { drawCircle(red, 9f, px(it)) }
                        if (a != null && b != null) drawLine(red, px(a!!), px(b!!), 4f)
                    }
                }
                Text("Where does north point on this drawing? Turn the compass to match the drawing's north arrow (0° means north is already at the top).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(value = north, onValueChange = { north = Math.round(it).toFloat() }, valueRange = -180f..180f)
                Text("North is ${"%.0f".format(north)}° clockwise from the top.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                NumberField("Real length of that line", metres, { v -> metres = v }, Modifier.fillMaxWidth(), "m")
                Text(
                    if (pxDist > 0) "The line is %.0f pixels long.".format(pxDist) else "Tap the first point, then the second.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton("Cancel", onClick = onCancel, modifier = Modifier.weight(1f))
                    PrimaryButton("Use this scale", onClick = { onDone(metres / pxDist, north.toDouble()) }, enabled = pxDist > 5 && metres > 0, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** Full-screen viewer: a 360° (2:1) frame can be looked around by dragging; any other frame is shown flat. */
@Composable
private fun LookDialog(frame: ImageBitmap, onClose: () -> Unit) {
    val is360 = frame.width.toFloat() / frame.height in 1.8f..2.2f
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Box(Modifier.fillMaxSize()) {
                if (is360) Look360(frame) else Image(frame, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                Icon(
                    Icons.Rounded.Close, "Close", tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).size(48.dp).clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.5f)).bounceClick(onClick = onClose).padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun Look360(frame: ImageBitmap) {
    val src = remember(frame) {
        val b = Bitmap.createScaledBitmap(frame.asAndroidBitmap(), 1024, 512, true)
        IntArray(1024 * 512).also { b.getPixels(it, 0, 1024, 0, 0, 1024, 512) }
    }
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    var fov by remember { mutableFloatStateOf(90f) }
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(yaw, pitch, fov) {
        val px = withContext(Dispatchers.Default) { Geo.lookAround(src, 1024, 512, yaw.toDouble(), pitch.toDouble(), fov.toDouble(), 540, 360) }
        shown = Bitmap.createBitmap(px, 540, 360, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.5f).pointerInput(Unit) {
                detectDragGestures { change, d ->
                    change.consume()
                    val k = 0.2f * fov / 90f
                    yaw -= d.x * k
                    pitch = (pitch + d.y * k).coerceIn(-85f, 85f)
                }
            },
        ) { shown?.let { Image(it, "360° view", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) } }
        Text("Drag to look around", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp).align(Alignment.CenterHorizontally))
        Slider(value = 130f - fov, onValueChange = { fov = 130f - it }, valueRange = 20f..90f, modifier = Modifier.padding(horizontal = 32.dp))
        Text("Zoom", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}
