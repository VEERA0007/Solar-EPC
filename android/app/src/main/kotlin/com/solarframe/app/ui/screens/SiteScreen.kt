package com.solarframe.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
                        Image(
                            m.image, "Satellite picture of the site", contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(18.dp)),
                        )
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
                    CardTitle("3  360° video (optional)", "Pick the video you recorded on the roof. SolarFrame takes pictures from it so you can look around while you draw: tanks, parapets, the lift room.")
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
