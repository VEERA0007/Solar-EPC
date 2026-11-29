package com.solarframe.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A roof area on the survey sheet. Sheet frame: x to the right, y up, metres. */
data class Part(
    val name: String,
    val x: Double,
    val y: Double,
    val w: Double,
    val d: Double,
    val kind: String = "table",        // "table" = elevated tilted tables, "flush" = modules lie on a sloped roof
    val level: Double = 0.0,           // height of this roof above the lowest roof, metres
    val dir: String = "down",          // flush parts: the direction the roof slopes down
    val slope: Double = 12.0,          // flush parts: roof slope, degrees
    val rot: Double = 0.0,             // table parts: turned counter-clockwise about the centre, degrees
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("name", name); put("x", x); put("y", y); put("w", w); put("d", d); put("kind", kind); put("level", level)
        if (kind == "flush") { put("dir", dir); put("slope", slope) } else if (rot != 0.0) put("rot", rot)
    }

    /** The four corners (sheet metres), turned by [rot] about the centre. */
    fun corners(): List<Pair<Double, Double>> {
        val cx = x + w / 2; val cy = y + d / 2
        val r = if (kind == "flush") 0.0 else Math.toRadians(rot)
        val c = Math.cos(r); val s = Math.sin(r)
        return listOf(-w / 2 to -d / 2, w / 2 to -d / 2, w / 2 to d / 2, -w / 2 to d / 2).map { (a, b) -> (cx + a * c - b * s) to (cy + a * s + b * c) }
    }

    companion object {
        fun fromJson(e: JsonElement): Part? {
            val o = e.obj() ?: return null
            return Part(o.field("name").str("Area"), o.field("x").dbl(), o.field("y").dbl(), o.field("w").dbl(5.0),
                o.field("d").dbl(5.0), o.field("kind").str("table"), o.field("level").dbl(), o.field("dir").str("down"),
                o.field("slope").dbl(12.0), o.field("rot").dbl())
        }
    }
}

/** Something that can cast a shadow: a tank, a lift room, a parapet. */
data class Obstacle(
    val name: String,
    val shape: String,                 // "rect" or "round" (round: w is the diameter)
    val x: Double,
    val y: Double,
    val w: Double,
    val d: Double,
    val h: Double,                     // height, metres
    val base: Double = 0.0,            // height of its base above the lowest roof
) {
    /** A walkway is a keep-out strip: no modules on it, no shadow from it. */
    val isWalkway: Boolean get() = name.trim().startsWith("Walkway", ignoreCase = true)

    fun toJson(): JsonObject = buildJsonObject {
        put("name", name); put("shape", shape); put("x", x); put("y", y); put("w", w)
        put("d", if (shape == "round") w else d); put("h", h); put("base", base)
    }

    companion object {
        fun fromJson(e: JsonElement): Obstacle? {
            val o = e.obj() ?: return null
            return Obstacle(o.field("name").str("Obstacle"), o.field("shape").str("rect"), o.field("x").dbl(), o.field("y").dbl(),
                o.field("w").dbl(2.0), o.field("d").dbl(2.0), o.field("h").dbl(2.0), o.field("base").dbl())
        }
    }
}

data class Project(
    val name: String = "New project",
    val lat: Double = 17.385,
    val lon: Double = 78.4867,
    val buildingHeightM: Double = 12.0,
    val parapetM: Double = 1.0,
    val moduleLengthMm: Double = 2278.0,
    val moduleWidthMm: Double = 1134.0,
    val moduleWatt: Double = 550.0,
    val moduleKg: Double = 27.5,
    val portrait: Boolean = true,
    val tiltDeg: Double? = null,       // null: the server suggests one for the latitude
    val rows: Int = 2,
    val lowEdgeMm: Double = 600.0,
    val gapMm: Double = 20.0,
    val setbackM: Double = 0.5,
    val clearanceM: Double = 0.5,
    val sheetTopDeg: Double = 0.0,
    val basicWindSpeed: Double? = null, // null: the server estimates it from the nearest cities
    val parts: List<Part> = listOf(Part("Main roof", 0.0, 0.0, 16.0, 12.0)),
    val obstacles: List<Obstacle> = emptyList(),
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("name", name)
        put("location", buildJsonObject { put("lat", lat); put("lon", lon) })
        put("buildingHeightM", buildingHeightM)
        put("parapetM", parapetM)
        put("module", buildJsonObject {
            put("lengthMm", moduleLengthMm); put("widthMm", moduleWidthMm); put("watt", moduleWatt); put("portrait", portrait)
        })
        put("loads", buildJsonObject { put("modKg", moduleKg) })
        put("array", buildJsonObject {
            if (tiltDeg != null) put("tiltDeg", tiltDeg)
            put("rows", rows); put("lowEdgeMm", lowEdgeMm); put("gapMm", gapMm)
            put("setbackM", setbackM); put("clearanceM", clearanceM); put("sheetTopDeg", sheetTopDeg)
        })
        if (basicWindSpeed != null) put("wind", buildJsonObject { put("Vb", basicWindSpeed) })
        put("parts", JsonArray(parts.map { it.toJson() }))
        put("obstacles", JsonArray(obstacles.map { it.toJson() }))
    }

    /** Roof area covered by the parts, square metres (rectangles, overlaps counted twice: a planning figure). */
    val roofAreaM2: Double get() = parts.sumOf { it.w * it.d }

    companion object {
        fun fromJson(o: JsonObject): Project {
            val d = Project()
            val loc = o.field("location").obj()
            val m = o.field("module").obj()
            val a = o.field("array").obj()
            return Project(
                name = o.field("name").str(d.name),
                lat = loc.field("lat").dbl(d.lat), lon = loc.field("lon").dbl(d.lon),
                buildingHeightM = o.field("buildingHeightM").dbl(d.buildingHeightM), parapetM = o.field("parapetM").dbl(d.parapetM),
                moduleLengthMm = m.field("lengthMm").dbl(d.moduleLengthMm), moduleWidthMm = m.field("widthMm").dbl(d.moduleWidthMm),
                moduleWatt = m.field("watt").dbl(d.moduleWatt), portrait = m.field("portrait").bool(true),
                moduleKg = o.field("loads").obj().field("modKg").dbl(d.moduleKg),
                tiltDeg = a.field("tiltDeg").dblOrNull(), rows = a.field("rows").int(d.rows),
                lowEdgeMm = a.field("lowEdgeMm").dbl(d.lowEdgeMm), gapMm = a.field("gapMm").dbl(d.gapMm),
                setbackM = a.field("setbackM").dbl(d.setbackM), clearanceM = a.field("clearanceM").dbl(d.clearanceM),
                sheetTopDeg = a.field("sheetTopDeg").dbl(d.sheetTopDeg),
                basicWindSpeed = o.field("wind").obj().field("Vb").dblOrNull(),
                parts = o.field("parts").list().mapNotNull { Part.fromJson(it) },
                obstacles = o.field("obstacles").list().mapNotNull { Obstacle.fromJson(it) },
            )
        }
    }
}

/** Common module sizes so a new user does not have to type them. */
data class ModulePreset(val label: String, val lengthMm: Double, val widthMm: Double, val watt: Double, val kg: Double)

val MODULE_PRESETS = listOf(
    ModulePreset("550 Wp  2278 x 1134", 2278.0, 1134.0, 550.0, 27.5),
    ModulePreset("575 Wp  2278 x 1134", 2278.0, 1134.0, 575.0, 28.0),
    ModulePreset("615 Wp  2382 x 1134", 2382.0, 1134.0, 615.0, 32.0),
    ModulePreset("540 Wp  2256 x 1133", 2256.0, 1133.0, 540.0, 27.2),
    ModulePreset("440 Wp  1762 x 1134", 1762.0, 1134.0, 440.0, 21.5),
)
