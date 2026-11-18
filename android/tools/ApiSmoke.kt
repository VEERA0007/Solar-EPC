// Compiles and runs the app's data layer (models, JSON parsing, HTTP client) against a live SolarFrame server on the JVM.
// Run: android/tools/run-smoke.sh   (starts the Python API on port 8089 and checks every call the app makes)
import com.solarframe.app.data.*
import kotlinx.coroutines.runBlocking

var failures = 0
fun check(ok: Boolean, what: String) { if (ok) println("PASS: $what") else { failures++; println("FAIL: $what") } }

fun main(args: Array<String>) = runBlocking {
    val api = SolarApi(args.getOrElse(0) { "http://127.0.0.1:8089" })
    check(api.health(), "health")

    val site = api.site(17.385, 78.4867)
    check(site.basicWindSpeed == 44.0 && site.suggestedTiltDeg in 8.0..22.0, "site estimate vb=${site.basicWindSpeed} tilt=${site.suggestedTiltDeg}")

    val p = Project(
        name = "Smoke roof", tiltDeg = 15.0, moduleWatt = 615.0, sheetTopDeg = 20.0,
        parts = listOf(Part("Main", 0.0, 0.0, 16.0, 20.0)),
        obstacles = listOf(Obstacle("Water tank", "round", 12.0, 12.0, 2.0, 2.0, 2.0)),
    )
    check(Project.fromJson(p.toJson()) == p, "project survives a JSON round trip")

    val r = api.evaluate(p)
    check(r.state == "pass", "design state ${r.state}")
    check(r.summary?.modules == 50 && Math.abs((r.summary?.kwp ?: 0.0) - 30.75) < 1e-9, "50 modules, 30.75 kWp")
    check(r.sections != null && r.sections!!.purlin.startsWith("RHS") && r.sections!!.column.startsWith("CHS"), "sections ${r.sections?.purlin} / ${r.sections?.column}")
    check(r.blocks.size == 3 && r.blocks.all { it.passed && it.memberUtil in 0.0..1.0 }, "3 blocks all pass")
    check(r.wind != null && r.wind!!.designSpeed > 40 && r.wind!!.members.size == 2, "wind ${r.wind?.designSpeed} m/s")
    check(r.tables.size == 3 && r.tables[0].cells.isNotEmpty() && r.tables[0].cells[0].size == 4, "geometry for drawing: ${r.tables.size} tables")
    check(r.obstacles.size == 1 && r.obstacles[0].poly.size >= 8, "obstacle outline")
    check(r.bom != null && r.bom!!.totalKg in 2000.0..5000.0 && r.bom!!.tables.last().name == "Walkway", "BOM ${r.bom?.totalKg} kg")
    check(!r.designId.isNullOrEmpty() && r.disclaimer.contains("PRELIMINARY"), "design id and disclaimer")

    val csv = api.export("/v1/designs/${r.designId}/bom.csv")
    check(csv.startsWith("Block,Sr. No."), "BOM csv export")
    val std = api.export("/v1/designs/${r.designId}/staad.std?block=0")
    check(std.contains("STAAD SPACE") && std.contains("SolarFrame"), "STAAD export")

    val sh = api.shading(p)
    check(sh.state == "ok" && sh.heatmap.size == 12 && sh.tables.size == 3 && sh.totalLossPct in 0.0..30.0, "shading ${"%.2f".format(sh.totalLossPct)} %")

    val miss = api.evaluate(Project(parts = emptyList()))
    check(miss.state == "missing" && miss.missing.isNotEmpty(), "missing inputs listed: ${miss.missing}")

    try { SolarApi("http://127.0.0.1:1").site(17.0, 78.0); check(false, "offline error") }
    catch (e: ApiException) { check(e.offline, "offline server gives a friendly error") }
    try { api.site(51.0, 0.0); check(false, "out-of-India error") }
    catch (e: ApiException) { check(e.message!!.contains("India"), "server error text reaches the user: ${e.message}") }

    println(if (failures == 0) "ALL PASS" else "$failures FAILED")
    if (failures != 0) System.exit(1)
}
