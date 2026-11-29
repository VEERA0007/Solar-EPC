package com.solarframe.app.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

data class Pt(val x: Double, val y: Double)

/** [cellZ] holds, per module, the height of its back edge and of its front edge above the lowest roof, metres. */
data class TableGeo(val name: String, val modules: Int, val cells: List<List<Pt>>, val cellZ: List<Pair<Double, Double>> = emptyList())

/** One steel member in sheet coordinates. role: 0 column, 1 rafter, 2 purlin, 3 brace or tie. */
class Member(val role: Int, val x1: Float, val y1: Float, val z1: Float, val x2: Float, val y2: Float, val z2: Float)

class SteelRow(val name: String, val section: String, val pieces: Int, val lengthM: Double, val kg: Double)

class StructureGeo(val members: List<Member>, val rows: List<SteelRow>, val totalKg: Double, val warnings: List<String>)

data class ObstacleGeo(val name: String, val poly: List<Pt>)

data class Summary(
    val modules: Int, val kwp: Double, val tiltDeg: Double, val pitchM: Double, val tables: Int, val layoutBlocks: Int,
)

data class Sections(
    val level: Int, val levels: Int, val purlin: String, val rafter: String, val column: String, val brace: String,
    val bolt: String, val fy: Double,
)

data class BlockResult(
    val name: String, val rows: Int, val perRow: Int, val state: String, val fails: List<String>,
    val memberUtil: Double, val displacementMm: Double, val swayUtil: Double, val swayMm: Double, val swayLimitMm: Double,
    val nodes: Int, val members: Int, val error: String?,
) {
    val passed: Boolean get() = state == "pass"
}

data class MemberCheck(val name: String, val bending: Double, val shear: Double, val deflMm: Double, val deflLimitMm: Double)

data class WindResult(
    val state: String, val designSpeed: Double, val pressurePa: Double, val designPressureKnM2: Double,
    val upliftKnM2: Double, val downKnM2: Double, val alongKnM2: Double,
    val members: List<MemberCheck>, val anchorUtil: Double, val upliftPerColumnKn: Double, val perBoltTensionKn: Double,
    val perBoltShearKn: Double, val fails: List<String>,
)

data class BomRow(val sr: Int, val part: String, val desc: String, val section: String, val lengthMm: Double, val qty: Int, val totalMm: Double, val kg: Double)

data class BomTable(val name: String, val modules: Int, val rows: List<BomRow>, val plate: BomRow?, val totalKg: Double)

data class Bom(val title: String, val totalKg: Double, val modules: Int, val tables: List<BomTable>)

data class DesignResult(
    val state: String,                       // pass, fail, missing, error
    val missing: List<String>,
    val notes: List<String>,
    val disclaimer: String,
    val designId: String?,
    val summary: Summary?,
    val sections: Sections?,
    val blocks: List<BlockResult>,
    val wind: WindResult?,
    val tables: List<TableGeo>,
    val obstacles: List<ObstacleGeo>,
    val bom: Bom?,
    val surveyWarnings: List<String>,
    val structure: StructureGeo? = null,
) {
    val passed: Boolean get() = state == "pass"
    val usable: Boolean get() = state == "pass" || state == "fail"
}

data class MonthLoss(val name: String, val lossPct: Double, val monthLossPct: List<Double>, val electricalLossPct: Double = 0.0)

/**
 * Near-shading result. [totalLossPct] is the plain beam loss (shaded share of the sunlight); [electricalLossPct] adds the
 * bypass-diode effect (module strings); [diffuseLossPct] is the sky light the obstacles and rows block. The two "with
 * diffuse" figures blend beam and diffuse by [diffuseFraction].
 */
data class ShadingResult(
    val state: String, val missing: List<String>, val modules: Int, val totalLossPct: Double,
    val tables: List<MonthLoss>, val heatmap: List<List<Double>>, val hours: List<Double>,
    val electricalLossPct: Double = 0.0, val diffuseLossPct: Double = 0.0, val diffuseFraction: Double = 0.25,
    val totalWithDiffusePct: Double = 0.0, val electricalWithDiffusePct: Double = 0.0,
    val stepHours: Double = 1.0, val gridPerModule: Int = 4,
)

data class SiteEstimate(val basicWindSpeed: Double, val note: String, val suggestedTiltDeg: Double)

private fun pts(e: JsonElement?): List<Pt> = e.list().map { p -> val a = p.list(); Pt(a.getOrNull(0).dbl(), a.getOrNull(1).dbl()) }

private fun bomRow(o: JsonObject): BomRow = BomRow(
    o.field("sr").int(), o.field("part").str(), o.field("desc").str(), o.field("sec").str(),
    o.field("len").dbl(), o.field("qty").int(), o.field("tot").dbl(), o.field("wt").dbl(),
)

private fun bomTable(o: JsonObject): BomTable = BomTable(
    o.field("name").str(), o.field("mods").int(), o.field("rows").list().mapNotNull { it.obj()?.let(::bomRow) },
    o.field("plate").obj()?.let(::bomRow), o.field("total").dbl(),
)

private fun sec(label: String, o: JsonObject?, round: Boolean): String =
    if (o == null) "" else if (round) "$label ${fmt(o.field("d").dbl())} x ${fmt(o.field("t").dbl())}"
    else "$label ${fmt(o.field("b").dbl())} x ${fmt(o.field("h").dbl())} x ${fmt(o.field("t").dbl())}"

private fun fmt(x: Double): String = if (x == Math.rint(x)) x.toLong().toString() else "%.1f".format(java.util.Locale.US, x)

fun parseDesign(root: JsonObject): DesignResult {
    val d = root.field("design").obj()
    val s = root.field("summary").obj()
    val w = root.field("wind").obj()
    val sv = root.field("survey").obj()
    val bom = root.field("bom").obj()
    val bomRes = bom.field("result").obj()
    val wind = if (w == null || w.field("state").str() == "missing") null else {
        fun mc(name: String, k: String): MemberCheck {
            val m = w.field(k).obj()
            return MemberCheck(name, m.field("maxUtil").dbl(), m.field("maxShear").dbl(), m.field("defl").dbl(), m.field("deflLimit").dbl())
        }
        val wp = w.field("w").obj()
        val anc = w.field("anc").obj()
        WindResult(
            w.field("state").str(), wp.field("Vz").dbl(), wp.field("pz").dbl(), w.field("pd").dbl(), w.field("wu").dbl(),
            w.field("wd").dbl(), w.field("wx").dbl(), listOf(mc("Purlin", "pur"), mc("Rafter", "raf")),
            anc.field("util").dbl(), anc.field("uplift").dbl(), anc.field("perBoltT").dbl(), anc.field("perBoltV").dbl(),
            w.field("fails").strings(),
        )
    }
    return DesignResult(
        state = root.field("state").str("error"),
        missing = root.field("missing").strings(),
        notes = root.field("notes").strings(),
        disclaimer = root.field("disclaimer").str(),
        designId = root.field("designId").let { if (it == null) null else it.str().ifEmpty { null } },
        summary = s?.let {
            Summary(it.field("modules").int(), it.field("kwp").dbl(), it.field("tiltDeg").dbl(), it.field("pitchM").dbl(),
                it.field("tables").int(), it.field("layoutBlocks").int())
        },
        sections = d?.let {
            val b = it.field("bolt").obj()
            Sections(it.field("level").int(), it.field("levels").int(), sec("RHS", it.field("purlin").obj(), false),
                sec("RHS", it.field("rafter").obj(), false), sec("CHS", it.field("column").obj(), true),
                sec("CHS", it.field("brace").obj(), true), "${b.field("d").str()} x ${b.field("n").int()} per column",
                it.field("fy").dbl())
        },
        blocks = root.field("blocks").list().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            BlockResult(o.field("name").str(), o.field("rows").int(), o.field("perRow").int(), o.field("state").str(),
                o.field("fails").strings(), o.field("maxMemberUtilisation").dbl(), o.field("maxDisplacementMm").dbl(),
                o.field("swayUtilisation").dbl(), o.field("swayMm").dbl(), o.field("swayLimitMm").dbl(),
                o.field("nodes").int(), o.field("members").int(), o.field("error").let { x -> x?.str()?.ifEmpty { null } })
        },
        wind = wind,
        tables = sv.field("tables").list().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            TableGeo(o.field("name").str(), o.field("modules").int(), o.field("cells").list().map { pts(it) },
                o.field("cellZ").list().map { z -> val a = z.list(); a.getOrNull(0).dbl() to a.getOrNull(1).dbl() })
        },
        obstacles = sv.field("obstacles").list().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            ObstacleGeo(o.field("name").str(), pts(o.field("poly")))
        },
        bom = bomRes?.let { r ->
            Bom(r.field("title").str(), r.field("total").dbl(), r.field("mods").int(),
                (r.field("blocks").list().mapNotNull { it.obj()?.let(::bomTable) }) +
                    listOfNotNull(r.field("walk").obj()?.let(::bomTable)))
        },
        surveyWarnings = sv.field("warnings").strings(),
        structure = parseStructure(root.field("structure").obj()),
    )
}

private fun parseStructure(o: JsonObject?): StructureGeo? {
    if (o == null) return null
    val members = ArrayList<Member>()
    o.field("tables").list().forEach { t ->
        t.obj().field("members").list().forEach { m ->
            val a = m.list()
            if (a.size >= 7) members += Member(a[0].int(), a[1].dbl().toFloat(), a[2].dbl().toFloat(), a[3].dbl().toFloat(), a[4].dbl().toFloat(), a[5].dbl().toFloat(), a[6].dbl().toFloat())
        }
    }
    val sch = o.field("schedule").obj()
    val rows = sch.field("rows").list().mapNotNull { r ->
        val x = r.obj() ?: return@mapNotNull null
        SteelRow(x.field("name").str(), x.field("section").str(), x.field("pieces").int(), x.field("lengthM").dbl(), x.field("kg").dbl())
    }
    return StructureGeo(members, rows, sch.field("totalKg").dbl(), o.field("warnings").strings())
}

fun parseShading(root: JsonObject): ShadingResult = ShadingResult(
    state = root.field("state").str("error"),
    missing = root.field("missing").strings(),
    modules = root.field("modules").int(),
    totalLossPct = root.field("totalLossPct").dbl(),
    tables = root.field("tables").list().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        MonthLoss(o.field("name").str(), o.field("lossPct").dbl(), o.field("monthLossPct").list().map { it.dbl() }, o.field("electricalLossPct").dbl())
    },
    heatmap = root.field("heatmap").list().map { row -> row.list().map { it.dbl() } },
    hours = root.field("heatmapHours").list().map { it.dbl() },
    electricalLossPct = root.field("electricalLossPct").dbl(),
    diffuseLossPct = root.field("diffuseLossPct").dbl(),
    diffuseFraction = root.field("diffuseFraction").dbl(0.25),
    totalWithDiffusePct = root.field("totalWithDiffusePct").dbl(),
    electricalWithDiffusePct = root.field("electricalWithDiffusePct").dbl(),
    stepHours = root.field("settings").obj().field("stepHours").dbl(1.0),
    gridPerModule = root.field("settings").obj().field("gridPerModule").int(4),
)

fun parseSite(root: JsonObject): SiteEstimate {
    val w = root.field("basicWindSpeed").obj()
    return SiteEstimate(w.field("vb").dbl(50.0), w.field("note").str(), root.field("suggestedTiltDeg").dbl(15.0))
}
