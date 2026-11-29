package com.solarframe.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val RELEASE_API = "https://api.github.com/repos/VEERA0007/SolarFrame/releases/tags/latest"
private const val APK_URL = "https://github.com/VEERA0007/SolarFrame/releases/download/latest/SolarFrame.apk"

private class Found(val build: Int, val name: String, val sizeBytes: Long)

private sealed interface Phase {
    data object Idle : Phase
    class Available(val found: Found) : Phase
    class Downloading(val found: Found, val done: Long, val total: Long) : Phase
    class Ready(val found: Found, val file: File) : Phase
    class Failed(val found: Found, val message: String) : Phase
}

private fun installedBuild(ctx: Context): Pair<Int, String> {
    val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    @Suppress("DEPRECATION") val code = if (android.os.Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else pi.versionCode
    return code to (pi.versionName ?: "1.0.$code")
}

private suspend fun fetchLatest(): Found? = withContext(Dispatchers.IO) {
    val c = URL(RELEASE_API).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        if (c.responseCode != 200) return@withContext null
        val j = JSONObject(c.inputStream.bufferedReader().readText())
        val build = Regex("build (\\d+)").find(j.optString("body"))?.groupValues?.get(1)?.toIntOrNull() ?: return@withContext null
        val asset = j.optJSONArray("assets")?.optJSONObject(0)
        Found(build, "1.0.$build", asset?.optLong("size") ?: 0L)
    } finally { c.disconnect() }
}

private suspend fun download(ctx: Context, found: Found, onProgress: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
    val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
    val out = File(dir, "SolarFrame-update.apk")
    val c = URL(APK_URL).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 15000; c.readTimeout = 30000; c.instanceFollowRedirects = true
        if (c.responseCode != 200) error("Download failed (${c.responseCode}).")
        val total = c.contentLengthLong.takeIf { it > 0 } ?: found.sizeBytes
        var done = 0L; var last = 0L
        c.inputStream.use { ins -> out.outputStream().use { os ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                if (!isActive) error("cancelled")
                val n = ins.read(buf); if (n < 0) break
                os.write(buf, 0, n); done += n
                if (done - last > 256 * 1024) { last = done; onProgress(done, total) }
            }
        } }
        onProgress(done, total)
        out
    } finally { c.disconnect() }
}

private fun install(ctx: Context, apk: File): String? {
    if (!ctx.packageManager.canRequestPackageInstalls()) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Allow SolarFrame to install apps, go back, then tap Install again."
    }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apk)
    ctx.startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    return null
}

/** Checks GitHub once per launch; when a newer build is published, offers to download and install it inside the app. */
@Composable
fun UpdateHost() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf<Phase>(Phase.Idle) }
    var hint by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var dismissed by remember { mutableStateOf(false) }
    val (haveBuild, haveName) = remember { installedBuild(ctx) }

    LaunchedEffect(Unit) {
        try { fetchLatest()?.let { if (it.build > haveBuild) phase = Phase.Available(it) } } catch (_: Exception) { }
    }
    val p = phase
    if (p is Phase.Idle || dismissed) return
    val found = when (p) { is Phase.Available -> p.found; is Phase.Downloading -> p.found; is Phase.Ready -> p.found; is Phase.Failed -> p.found; else -> return }

    fun start() {
        phase = Phase.Downloading(found, 0, found.sizeBytes); hint = null
        job = scope.launch {
            try {
                val f = download(ctx, found) { d, t -> phase = Phase.Downloading(found, d, t) }
                phase = Phase.Ready(found, f)
                hint = install(ctx, f)
            } catch (e: Exception) {
                if (e.message != "cancelled") phase = Phase.Failed(found, e.message ?: "Download failed.")
            }
        }
    }

    Dialog(onDismissRequest = { if (p !is Phase.Downloading) dismissed = true }) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Update available", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            Text("A new version of SolarFrame is ready.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("v$haveName", Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("  →  ", color = MaterialTheme.colorScheme.primary)
                Text("v${found.name}", Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)).padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
            }
            when (p) {
                is Phase.Downloading -> {
                    val frac = if (p.total > 0) (p.done.toFloat() / p.total).coerceIn(0f, 1f) else 0f
                    val shown by animateFloatAsState(frac, label = "dl")
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceAtLeast(0.03f)).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("%.1f / %.1f MB".format(p.done / 1048576.0, p.total / 1048576.0), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${(frac * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    SoftButton("Cancel", { job?.cancel(); phase = Phase.Available(found) }, Modifier.fillMaxWidth())
                }
                is Phase.Ready -> {
                    hint?.let { Banner(it, Kind.Info) }
                    PrimaryButton("Install", { hint = install(ctx, p.file) }, Modifier.fillMaxWidth())
                    SoftButton("Later", { dismissed = true }, Modifier.fillMaxWidth())
                }
                is Phase.Failed -> {
                    Banner(p.message, Kind.Bad)
                    PrimaryButton("Try again", { start() }, Modifier.fillMaxWidth())
                    SoftButton("Later", { dismissed = true }, Modifier.fillMaxWidth())
                }
                else -> {
                    PrimaryButton("Update now", { start() }, Modifier.fillMaxWidth())
                    SoftButton("Later", { dismissed = true }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}
