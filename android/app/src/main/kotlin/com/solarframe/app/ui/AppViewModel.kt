package com.solarframe.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import com.solarframe.app.data.ALL_CHECK_IDS
import com.solarframe.app.data.MapView
import com.solarframe.app.data.ShareFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.solarframe.app.data.ApiException
import com.solarframe.app.data.DesignResult
import com.solarframe.app.data.Engine
import com.solarframe.app.data.LocalEngine
import com.solarframe.app.data.Part
import com.solarframe.app.data.Project
import com.solarframe.app.data.SiteException
import com.solarframe.app.data.SiteFiles
import com.solarframe.app.data.SiteMapState
import com.solarframe.app.data.SiteTools
import com.solarframe.app.data.ShadingResult
import com.solarframe.app.data.SiteEstimate
import com.solarframe.app.data.SolarApi
import com.solarframe.app.data.Store
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a long server call stands. [Done] remembers the project it was computed for so the screen can say "out of date". */
sealed interface Load<out T> {
    data object Idle : Load<Nothing>
    data object Busy : Load<Nothing>
    data class Done<T>(val value: T, val forProject: Project) : Load<T>
    data class Failed(val message: String, val offline: Boolean) : Load<Nothing>
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val remote = SolarApi(store.loadServer())
    private val local = LocalEngine(app)

    var project by mutableStateOf(store.loadProject())
        private set
    var server by mutableStateOf(store.loadServer())
        private set
    /** false: the Python engines run inside the app. true: they run on the server at [server]. */
    var useServer by mutableStateOf(store.loadUseServer())
        private set
    private val api: Engine get() = if (useServer) remote else local
    var design: Load<DesignResult> by mutableStateOf(Load.Idle)
        private set
    var shading: Load<ShadingResult> by mutableStateOf(Load.Idle)
        private set
    var siteBusy by mutableStateOf(false)
        private set
    var siteNote: String? by mutableStateOf(null)
        private set
    var siteError: String? by mutableStateOf(null)
        private set
    /** null = unknown, true = reachable, false = not reachable */
    var online: Boolean? by mutableStateOf(null)
        private set

    // ---- the site: live location, satellite picture, 360° video frames
    private val files = SiteFiles(app)
    var map: SiteMapState? by mutableStateOf(null)
        private set
    var frames: List<ImageBitmap> by mutableStateOf(emptyList())
        private set
    var locBusy by mutableStateOf(false)
        private set
    var mapBusy by mutableStateOf(false)
        private set
    var videoBusy by mutableStateOf(false)
        private set
    var accuracyM: Float? by mutableStateOf(null)
        private set
    var siteProblem: String? by mutableStateOf(null)
        private set
    var videoProblem: String? by mutableStateOf(null)
        private set

    // ---- the site drawing the user uploads (a plan, a sketch) and its scale
    var drawing: SiteMapState? by mutableStateOf(null)
        private set
    var drawingDraft: ImageBitmap? by mutableStateOf(null)
        private set
    private var draftBmp: Bitmap? = null
    var drawingProblem: String? by mutableStateOf(null)
        private set
    /** 0 = satellite picture behind the roof editor, 1 = the uploaded drawing. */
    var backdrop by mutableIntStateOf(0)
    val backdropMap: SiteMapState?
        get() = if (backdrop == 1) (drawing ?: map) else (map ?: drawing)

    // ---- exports and sign-off
    var exporting: String? by mutableStateOf(null)
        private set
    var exportProblem: String? by mutableStateOf(null)
        private set
    var checks: Set<String> by mutableStateOf(store.loadChecks())
        private set
    var completedAt: String? by mutableStateOf(store.loadCompletedAt())
        private set

    private var designJob: Job? = null
    private var shadingJob: Job? = null

    init {
        checkServer()
        viewModelScope.launch {
            val (m, f) = withContext(Dispatchers.IO) { files.loadMap() to files.loadFrames() }
            map = m; frames = f
            val d = withContext(Dispatchers.IO) { files.loadDrawing(project.lat, project.lon) }
            drawing = d
            if (d != null) backdrop = 1
        }
    }

    val designIsStale: Boolean get() = (design as? Load.Done)?.let { it.forProject != project } ?: false
    val shadingIsStale: Boolean get() = (shading as? Load.Done)?.let { it.forProject != project } ?: false

    fun edit(change: (Project) -> Project) {
        project = change(project)
        store.saveProject(project)
    }

    fun newProject() {
        files.clearMap(); map = null; accuracyM = null; siteProblem = null
        files.clearDrawing(); drawing = null; backdrop = 0
        checks = emptySet(); completedAt = null; store.saveChecks(checks); store.saveCompletedAt(null)
        designJob?.cancel(); shadingJob?.cancel()
        project = Project()
        store.saveProject(project)
        design = Load.Idle
        shading = Load.Idle
        siteNote = null
    }

    fun reportSiteProblem(msg: String?) { siteProblem = msg }

    /** The user chose a drawing picture: show it so the scale can be set before it is used. */
    fun pickDrawing(uri: Uri) {
        drawingProblem = null
        viewModelScope.launch {
            try {
                val b = SiteTools.readImage(getApplication(), uri)
                draftBmp = b; drawingDraft = b.asImageBitmap()
            } catch (e: SiteException) {
                drawingProblem = e.message
            } catch (e: Exception) {
                drawingProblem = "Could not open that picture."
            }
        }
    }

    fun recalibrateDrawing() {
        val d = drawing ?: return
        draftBmp = d.image.asAndroidBitmap(); drawingDraft = d.image
    }

    fun cancelDrawing() { draftBmp = null; drawingDraft = null }

    /** The user told us how long a line on the drawing really is: store the picture with that scale. */
    fun calibrateDrawing(metresPerPixel: Double, northDeg: Double = 0.0) {
        val src = draftBmp ?: return
        viewModelScope.launch {
            // north is up in the roof sheet, so a drawing whose north points elsewhere is turned to match
            val b = withContext(Dispatchers.Default) {
                if (kotlin.math.abs(northDeg) < 0.5) src else {
                    val m = android.graphics.Matrix().apply { postRotate((-northDeg).toFloat(), src.width / 2f, src.height / 2f) }
                    val turned = android.graphics.Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
                    val out = android.graphics.Bitmap.createBitmap(turned.width, turned.height, android.graphics.Bitmap.Config.ARGB_8888)
                    val cv = android.graphics.Canvas(out); cv.drawColor(android.graphics.Color.WHITE); cv.drawBitmap(turned, 0f, 0f, null)
                    out
                }
            }
            withContext(Dispatchers.IO) { files.saveDrawing(b, metresPerPixel) }
            drawing = SiteMapState(b.asImageBitmap(), MapView(0, project.lat, project.lon, b.width, b.height, b.width / 2.0, b.height / 2.0, metresPerPixel))
            backdrop = 1
            draftBmp = null; drawingDraft = null
        }
    }

    fun removeDrawing() {
        files.clearDrawing(); drawing = null; backdrop = 0
    }

    /** Gets an export from the engine and opens the share sheet with it as a real file (.dxf, .dae, .csv). */
    fun exportFile(context: Context, path: String, fileName: String, mime: String, title: String) {
        if (exporting != null) return
        exporting = title; exportProblem = null
        viewModelScope.launch {
            try {
                val text = api.export(path)
                val uri = withContext(Dispatchers.IO) { ShareFile.write(context, fileName, text) }
                ShareFile.share(context, uri, mime, title)
            } catch (e: ApiException) {
                exportProblem = e.message ?: "Export failed."
            } catch (e: Exception) {
                exportProblem = "Could not share the file."
            } finally {
                exporting = null
            }
        }
    }

    fun toggleCheck(id: String) {
        checks = if (id in checks) checks - id else checks + id
        store.saveChecks(checks)
        if (completedAt != null && !checks.containsAll(ALL_CHECK_IDS)) { completedAt = null; store.saveCompletedAt(null) }
    }

    fun markSurveyComplete() {
        if (!checks.containsAll(ALL_CHECK_IDS)) return
        completedAt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())
        store.saveCompletedAt(completedAt)
    }

    /** Reads the phone's real-time position (the location permission must already be granted), then fetches the map. */
    fun useLiveLocation(zoom: Int = 19) {
        if (locBusy || mapBusy) return
        locBusy = true; siteProblem = null
        viewModelScope.launch {
            val loc = SiteTools.currentLocation(getApplication())
            locBusy = false
            if (loc == null) {
                siteProblem = "Could not get your location. Switch location on, go near a window or outside, and try again."
                return@launch
            }
            accuracyM = if (loc.hasAccuracy()) loc.accuracy else null
            edit { it.copy(lat = loc.latitude, lon = loc.longitude, sheetTopDeg = 0.0) }
            captureMap(zoom, resetShapes = true)
        }
    }

    /** Downloads the satellite picture for the project's coordinates. With [resetShapes] the roof starts again from a fresh rectangle. */
    fun captureMap(zoom: Int = map?.view?.zoom ?: 19, resetShapes: Boolean = false) {
        if (mapBusy) return
        mapBusy = true; siteProblem = null
        val p = project
        viewModelScope.launch {
            try {
                val (bmp, view) = SiteTools.captureMap(p.lat, p.lon, zoom)
                withContext(Dispatchers.IO) { files.saveMap(bmp, view) }
                map = SiteMapState(bmp.asImageBitmap(), view)
                if (resetShapes) {
                    edit { it.copy(sheetTopDeg = 0.0, parts = listOf(Part("Main roof", -6.0, -5.0, 12.0, 10.0)), obstacles = emptyList()) }
                    design = Load.Idle; shading = Load.Idle
                }
                estimateSite()
            } catch (e: SiteException) {
                siteProblem = e.message
            } catch (e: Exception) {
                siteProblem = "Could not get the map picture. Check the internet connection."
            } finally {
                mapBusy = false
            }
        }
    }

    /** Takes still frames out of a 360° video the user chose, as reference pictures while drawing the roof. */
    fun importVideo(uri: Uri) {
        if (videoBusy) return
        videoBusy = true; videoProblem = null
        viewModelScope.launch {
            try {
                val bmps = SiteTools.extractFrames(getApplication(), uri)
                withContext(Dispatchers.IO) { files.saveFrames(bmps) }
                frames = bmps.map { it.asImageBitmap() }
            } catch (e: SiteException) {
                videoProblem = e.message
            } catch (e: Exception) {
                videoProblem = "Could not read that video."
            } finally {
                videoBusy = false
            }
        }
    }

    fun setEngine(useServer: Boolean, url: String) {
        this.useServer = useServer
        server = url.trim()
        remote.baseUrl = server
        store.saveUseServer(useServer)
        store.saveServer(server)
        checkServer()
    }

    fun checkServer(onResult: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            val ok = api.health()
            online = ok
            onResult?.invoke(ok)
        }
    }

    /** Asks the server for a wind-speed estimate and a tilt for the project's location and fills both in. */
    fun estimateSite() {
        if (siteBusy) return
        siteBusy = true; siteError = null
        viewModelScope.launch {
            try {
                val s: SiteEstimate = api.site(project.lat, project.lon)
                edit { it.copy(basicWindSpeed = s.basicWindSpeed, tiltDeg = s.suggestedTiltDeg) }
                siteNote = "Wind ${s.basicWindSpeed.toInt()} m/s and tilt ${s.suggestedTiltDeg.toInt()}° filled in. ${s.note}"
                online = true
            } catch (e: ApiException) {
                siteError = e.message
                if (e.offline) online = false
            } finally {
                siteBusy = false
            }
        }
    }

    fun runDesign() {
        designJob?.cancel()
        val p = project
        design = Load.Busy
        designJob = viewModelScope.launch {
            design = try {
                val r = api.evaluate(p)
                online = true
                Load.Done(r, p)
            } catch (e: ApiException) {
                if (e.offline) online = false
                Load.Failed(e.message ?: "Something went wrong.", e.offline)
            }
        }
    }

    fun runShading() {
        shadingJob?.cancel()
        val p = project
        shading = Load.Busy
        shadingJob = viewModelScope.launch {
            shading = try {
                val r = api.shading(p)
                online = true
                Load.Done(r, p)
            } catch (e: ApiException) {
                if (e.offline) online = false
                Load.Failed(e.message ?: "Something went wrong.", e.offline)
            }
        }
    }

    /** Fetches an export from the server and hands the text back (the screen then opens the share sheet). */
    fun export(path: String, onText: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                onText(api.export(path))
            } catch (e: ApiException) {
                onError(e.message ?: "Export failed.")
            }
        }
    }
}
