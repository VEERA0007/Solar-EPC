"""Survey: roof parts and obstacles from the site-survey sheet -> module placement, counts and Layout blocks.

Geometry only. The sheet is hand measured, so everything here is
a planning count: the roof survey governs and nothing is approved. Frames: sheet (x right, y up, metres) ->
compass (e east, n north) using the bearing of the sheet top -> row frame (s along rows, t toward the array azimuth).
"""
import math

from . import place as P
from . import shadow as E
from .jsnum import js_round, js_str, to_fixed

RAD = math.pi / 180
MAXBLOCKS = 100


def _isnum(v):
    return isinstance(v, (int, float)) and not isinstance(v, bool) and math.isfinite(v)


def _gt(v, lo):
    return isinstance(v, (int, float)) and not isinstance(v, bool) and v > lo


def _chk(v, lo, hi):
    return _isnum(v) and lo <= v <= hi


def sheet_to_en(p, top):
    b = top * RAD
    return [p[0] * math.cos(b) + p[1] * math.sin(b), -p[0] * math.sin(b) + p[1] * math.cos(b)]


def en_to_sheet(p, top):
    b = top * RAD
    return [p[0] * math.cos(b) - p[1] * math.sin(b), p[0] * math.sin(b) + p[1] * math.cos(b)]


def en_to_st(p, az):
    g = az * RAD
    return [p[0] * math.cos(g) - p[1] * math.sin(g), p[0] * math.sin(g) + p[1] * math.cos(g)]


def st_to_en(p, az):
    g = az * RAD
    return [p[0] * math.cos(g) + p[1] * math.sin(g), -p[0] * math.sin(g) + p[1] * math.cos(g)]


def rect_pts(x, y, w, d):
    return [[x, y], [x + w, y], [x + w, y + d], [x, y + d]]


def is_walkway(o):
    """An obstacle drawn as a walkway: a keep-out strip on the floor that never casts a shadow."""
    return str(o.get("name") or "").strip().lower().startswith("walkway")


def part_rect(p):
    """Corners of a roof part. Table parts may be turned by p["rot"] degrees (counter-clockwise, about the part centre),
    so a roof that is not square to the sheet can be drawn as it stands."""
    r = p.get("rot") or 0
    if p.get("kind") == "flush" or not r:
        return rect_pts(p["x"], p["y"], p["w"], p["d"])
    cx = p["x"] + p["w"] / 2
    cy = p["y"] + p["d"] / 2
    c = math.cos(r * RAD)
    s = math.sin(r * RAD)
    return [[cx + a * c - b * s, cy + a * s + b * c] for a, b in
            ((-p["w"] / 2, -p["d"] / 2), (p["w"] / 2, -p["d"] / 2), (p["w"] / 2, p["d"] / 2), (-p["w"] / 2, p["d"] / 2))]


def hull(pts):
    p = sorted((list(q) for q in pts), key=lambda a: (a[0], a[1]))
    if len(p) < 3:
        return p

    def cr(o, a, b):
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])

    lo, up = [], []
    for q in p:
        while len(lo) > 1 and cr(lo[-2], lo[-1], q) <= 0:
            lo.pop()
        lo.append(q)
    for q in reversed(p):
        while len(up) > 1 and cr(up[-2], up[-1], q) <= 0:
            up.pop()
        up.append(q)
    lo.pop()
    up.pop()
    return lo + up


def obstacle_poly(o):
    """Sheet frame; round = circumscribed 24-gon (never smaller than the real object)."""
    if o.get("shape") == "round":
        r = o["w"] / 2 / math.cos(math.pi / 24)
        cx = o["x"] + o["w"] / 2
        cy = o["y"] + o["w"] / 2
        return [[cx + r * math.cos(2 * math.pi * i / 24), cy + r * math.sin(2 * math.pi * i / 24)] for i in range(24)]
    return rect_pts(o["x"], o["y"], o["w"], o["d"])


def _hours(h1, h2):
    h = h1
    while h <= h2 + 1e-9:
        yield h
        h += 0.25


def sun_samples(inp):
    """[{alt,az}] on the chosen day, every 15 min."""
    sh = inp["shade"]
    if sh["mode"] == "crit":
        n = E.critical_day(inp["lat"])
        h1, h2 = inp["window"][0], inp["window"][1]
    else:
        n = E.day_of_year(sh["m"] - 1, sh["d"])
        h1, h2 = sh["from"], sh["to"]
    out = []
    for h in _hours(h1, h2):
        s = E.sun_pos(inp["lat"], n, h)
        if s["alt"] > 0.5:
            out.append({"alt": s["alt"], "az": s["az"], "h": h})
    return {"s": out, "day": n, "from": h1, "to": h2}


def shadow_hull(pts, hr, samples, hb=None):
    """Shadow zone on a plane. hr = body top above the plane; hb = body bottom above the plane (0 when the body
    stands on it). Envelope of all sample times (convex hull, slightly larger than the true area: safe side)."""
    hb = hb if (hb is not None and hb > 0) else 0
    allp = [] if hb > 0 else [list(p) for p in pts]
    for s in samples:
        t = math.tan(s["alt"] * RAD)
        for hh in (hb, hr):
            L = hh / t
            de = -L * math.sin(s["az"] * RAD)
            dn = -L * math.cos(s["az"] * RAD)
            for p in pts:
                allp.append([p[0] + de, p[1] + dn])
    return hull(allp)


def blocks_level(o, lvl):
    """Does an obstacle occupy a part's level? It must stand on or below that level and rise above it
    (h = 0 is a keep-out area and always counts)."""
    b = o["base"] if _gt(o.get("base"), 0) else 0
    return (not _gt(o.get("h"), 0)) or (b <= lvl + 1e-6 and o["h"] > lvl + 1e-6)


def group_tables(mods, w, gapM):
    """mods = [s,t] cells (one module wide); runs of adjacent cells in one band = one table."""
    by = {}
    for m in mods:
        by.setdefault(to_fixed(m[1], 4), []).append(m)
    out = []
    step = w + gapM
    for tk in sorted(float(k) for k in by):
        row = sorted(by[to_fixed(tk, 4)], key=lambda a: a[0])
        run = [row[0]]
        for i in range(1, len(row) + 1):
            if i < len(row) and abs(row[i][0] - row[i - 1][0] - step) < 1e-6:
                run.append(row[i])
            else:
                out.append({"s0": run[0][0], "t0": run[0][1], "per": len(run)})
                if i < len(row):
                    run = [row[i]]
    return out


def calc(inp):
    miss = []
    warn = []
    if not _chk(inp.get("top"), 0, 360):
        miss.append('Direction of the sheet top (which way the "Point South" arrow points)')
    if not _chk(inp.get("lat"), -60, 60):
        miss.append("Latitude on Site (−60 to 60)")
    if not _chk(inp.get("az"), 0, 360):
        miss.append("Array azimuth on Site")
    if not _chk(inp.get("tilt"), 0, 60):
        miss.append("Array tilt on Site (0–60°)")
    mod = inp.get("mod")
    if not (mod and _gt(mod.get("l"), 0) and _gt(mod.get("w"), 0)):
        miss.append("Module length and width (Auto Design)")
    if not (mod and _gt(mod.get("wp"), 0)):
        miss.append("Module Wp")
    if not _chk(inp.get("gapMm"), 0, 200):
        miss.append("Gap between modules (Layout, 0–200 mm)")
    parts = [p for p in (inp.get("parts") or []) if p.get("use") is not False]
    obs = inp.get("obs") or []
    hasTable = any(p.get("kind") != "flush" for p in parts)
    if not parts:
        miss.append("At least one roof part (name, position and size from the sheet)")
    if not _chk(inp.get("sb"), 0, 50):
        miss.append("Edge setback (m)")
    if not _chk(inp.get("cl"), 0, 50):
        miss.append("Obstacle clearance (m)")
    if not _chk(inp.get("rg"), 0, 50):
        miss.append("Extra row gap (m, 0 if none)")
    if hasTable:
        rows = inp.get("rows")
        if not (_isnum(rows) and 1 <= rows <= 8 and rows == js_round(rows)):
            miss.append("Modules up the slope per table (whole number, 1–8)")
        if not _chk(inp.get("lowMm"), 0, 10000):
            miss.append("Low-edge column height (mm, from the sheet's structure height)")
    sh = inp.get("shade") or {}
    if sh.get("mode") not in ("off", "crit", "custom"):
        miss.append("Obstacle shadow rule")
    elif sh["mode"] == "custom":
        if not (_chk(sh.get("m"), 1, 12) and sh["m"] == js_round(sh["m"]) and _chk(sh.get("d"), 1, 31)
                and sh["d"] == js_round(sh["d"])):
            miss.append("Shadow date (month and day)")
        if not (_chk(sh.get("from"), 5, 19) and _chk(sh.get("to"), 5, 19) and sh["from"] <= sh["to"]):
            miss.append("Shadow time window (solar hours, start not after end)")
    elif sh["mode"] == "crit":
        w = inp.get("window")
        if not (w and w[0] >= 6 and w[1] <= 18 and w[0] < w[1]):
            miss.append("Shade-free window (Shadow analysis)")
    for i, p in enumerate(parts):
        nm = p.get("name") or ("Part %d" % (i + 1))
        if not (_gt(p.get("w"), 0) and _gt(p.get("d"), 0)) or not _isnum(p.get("x")) or not _isnum(p.get("y")):
            miss.append(nm + ": position and size")
        if p.get("kind") == "flush":
            if p.get("dir") not in ("up", "down", "left", "right"):
                miss.append(nm + ": direction the roof falls")
            if not _chk(p.get("slope"), 0, 45):
                miss.append(nm + ": roof slope (0–45°)")
        if p.get("level") is not None and not _chk(p["level"], -50, 100):
            miss.append(nm + ": level above the datum")
    for i, o in enumerate(obs):
        nm = o.get("name") or ("Obstacle %d" % (i + 1))
        if not _gt(o.get("w"), 0) or (o.get("shape") != "round" and not _gt(o.get("d"), 0)) \
                or not _isnum(o.get("x")) or not _isnum(o.get("y")):
            miss.append(nm + ": position and size")
        if not _chk(o.get("h"), 0, 200):
            miss.append(nm + ": height above the datum (0 = keep-out area only)")
        if _isnum(o.get("base")) and _gt(o.get("h"), 0) and not (o["base"] >= 0 and o["base"] < o["h"]):
            miss.append(nm + ": base level must be at least 0 and below its top height")
    if miss:
        return {"state": "missing", "missing": miss}

    gapM = inp["gapMm"] / 1000
    port = mod["port"]
    mw = mod["w"]
    ml = mod["l"]
    wAcross = mw if port else ml
    dSlope = ml if port else mw
    k = inp.get("rows") or 1
    res = {"state": "ok", "warnings": warn, "parts": [], "obstacles": [], "tables": [], "top": inp["top"],
           "az": inp["az"], "tilt": inp["tilt"], "wp": mod["wp"], "rows": k, "lowMm": inp.get("lowMm")}
    obsEN = [[sheet_to_en(p, inp["top"]) for p in obstacle_poly(o)] for o in obs]
    samples = None
    if sh["mode"] != "off":
        samples = sun_samples(inp)
        res["shadow"] = {"day": samples["day"], "from": samples["from"], "to": samples["to"], "mode": sh["mode"]}
        if not samples["s"]:
            warn.append("The sun is below the horizon for the whole shadow window, so no obstacle shadow was applied.")
    rp = None
    pitch = 0
    dPlan = 0
    tilt = inp["tilt"]
    if hasTable:
        depthSlope = k * dSlope + (k - 1) * gapM
        rp = E.row_pitch(inp["lat"], E.critical_day(inp["lat"]), inp["window"][0], inp["window"][1], depthSlope, tilt,
                         inp["az"])
        if not rp["usable"]:
            return {"state": "missing", "missing": ["The shade-free window has no sunshine on the critical day"]}
        pitch = rp["pitch"] + inp["rg"]
        dPlan = depthSlope * math.cos(tilt * RAD)
        res["pitch"] = pitch
        res["minPitch"] = rp["pitch"]
        res["depthSlope"] = depthSlope
        res["dPlan"] = dPlan
    for pi, p in enumerate(parts):
        name = p.get("name") or ("Part %d" % (pi + 1))
        rect = part_rect(p)
        out = {"name": name, "kind": "flush" if p.get("kind") == "flush" else "table", "modules": 0, "tables": [],
               "cells": [], "zones": [], "area": p["w"] * p["d"]}
        if p.get("kind") == "flush":
            c = math.cos(p["slope"] * RAD)
            d = p["dir"]
            ud = d in ("up", "down")

            def to_pl(q, p=p, c=c, ud=ud):
                a = q[0] - p["x"]
                b = q[1] - p["y"]
                return [a, b / c] if ud else [b, a / c]

            def from_pl(u, v, p=p, c=c, ud=ud):
                return [p["x"] + u, p["y"] + v * c] if ud else [p["x"] + v * c, p["y"] + u]

            poly = [to_pl(q) for q in rect]
            ob = [[to_pl(q) for q in obstacle_poly(o)] for o in obs]
            face = {"up": [0, 1], "down": [0, -1], "left": [-1, 0], "right": [1, 0]}[d]
            fe = sheet_to_en(face, inp["top"])
            out["slope"] = p["slope"]
            out["facing"] = ((math.fmod(math.atan2(fe[0], fe[1]) / RAD, 360)) + 360) % 360
            m = P.fit(poly, ob, {"w": wAcross, "d": dSlope, "gap": gapM, "pitch": dSlope + gapM, "setback": inp["sb"],
                                 "clear": inp["cl"]})
            for q in m:
                out["cells"].append([from_pl(z[0], z[1]) for z in
                                     [[q[0], q[1]], [q[0] + wAcross, q[1]], [q[0] + wAcross, q[1] + dSlope],
                                      [q[0], q[1] + dSlope]]])
            out["modules"] = len(m)
            out["planArea"] = p["w"] * p["d"]
            if samples and obs:
                warn.append(name + ": obstacle shadows are not evaluated on a sloped part; only the clearance applies.")
        else:
            lvl = p.get("level") or 0
            out["level"] = lvl
            zPlane = lvl + inp["lowMm"] / 1000
            polyEN = [sheet_to_en(q, inp["top"]) for q in rect]
            poly2 = [en_to_st(q, inp["az"]) for q in polyEN]
            ob2 = []
            walk = []
            for oi, o in enumerate(obsEN):
                if blocks_level(obs[oi], lvl):
                    if is_walkway(obs[oi]):             # a walkway keeps modules off the strip, with no extra clearance
                        walk.append([en_to_st(q, inp["az"]) for q in o])
                    else:
                        ob2.append([en_to_st(q, inp["az"]) for q in o])
            zones = []
            if samples and samples["s"]:
                for oi, o in enumerate(obs):
                    hr = o["h"] - zPlane
                    if not hr > 0 or is_walkway(o):
                        continue
                    hz = shadow_hull(obsEN[oi], hr, samples["s"], (o.get("base") or 0) - zPlane)
                    out["zones"].append([en_to_sheet(q, inp["top"]) for q in hz])
                    zones.append([en_to_st(q, inp["az"]) for q in hz])
            m2 = P.fit(poly2, ob2, {"w": wAcross, "d": dPlan, "gap": gapM, "pitch": pitch, "setback": inp["sb"],
                                    "clear": inp["cl"], "shade": zones + walk})
            tabs = group_tables(m2, wAcross, gapM)
            depth = k * dSlope + (k - 1) * gapM
            cosT = math.cos(tilt * RAD)
            sinT = math.sin(tilt * RAD)
            for ti, t in enumerate(tabs):
                tw = t["per"] * wAcross + (t["per"] - 1) * gapM
                corners = [en_to_sheet(st_to_en(z, inp["az"]), inp["top"]) for z in
                           [[t["s0"], t["t0"]], [t["s0"] + tw, t["t0"]], [t["s0"] + tw, t["t0"] + dPlan],
                            [t["s0"], t["t0"] + dPlan]]]
                cells = []
                for r in range(k):
                    for cI in range(t["per"]):
                        s1 = t["s0"] + cI * (wAcross + gapM)
                        t1 = t["t0"] + r * (dSlope + gapM) * cosT
                        cells.append([en_to_sheet(st_to_en(z, inp["az"]), inp["top"]) for z in
                                      [[s1, t1], [s1 + wAcross, t1], [s1 + wAcross, t1 + dSlope * cosT],
                                       [s1, t1 + dSlope * cosT]]])
                zF = lvl + inp["lowMm"] / 1000
                cellZ = []
                for r2_ in range(k):
                    zb = zF + (depth - (r2_ * (dSlope + gapM))) * sinT
                    for _ in range(t["per"]):
                        cellZ.append([zb, zb - dSlope * sinT])   # [back (high) edge, front (low) edge]
                tb = {"name": "%s T%d" % (name, ti + 1), "rows": k, "perRow": t["per"], "modules": k * t["per"],
                      "corners": corners, "cells": cells, "cellZ": cellZ, "zFront": zF, "zBack": zF + depth * sinT,
                      "part": name, "level": lvl, "st": {"s0": t["s0"], "t0": t["t0"], "tw": tw, "dPlan": dPlan}}
                out["tables"].append(tb)
                res["tables"].append(tb)
            out["modules"] = k * len(m2)
            out["bands"] = len({to_fixed(q[1], 4) for q in m2})
        res["parts"].append(out)
    res["obstacles"] = [{"name": o.get("name") or ("Obstacle %d" % (i + 1)), "poly": obstacle_poly(o), "h": o["h"],
                         "base": o["base"] if _gt(o.get("base"), 0) else 0, "shape": o.get("shape")}
                        for i, o in enumerate(obs)]
    tm = sum(p["modules"] for p in res["parts"] if p["kind"] != "flush")
    fm = sum(p["modules"] for p in res["parts"] if p["kind"] == "flush")
    res["tableModules"] = tm
    res["flushModules"] = fm
    res["modules"] = tm + fm
    res["kwp"] = res["modules"] * mod["wp"] / 1000
    res["partsKwp"] = [p["modules"] * mod["wp"] / 1000 for p in res["parts"]]
    if res["modules"] == 0:
        warn.append("No module fits with these sizes, setbacks and shadow rule.")
    return res


def layout_blocks(res, lowMm):
    """Layout blocks for the elevated tables only (one block per table, so steel quantities are never under-counted)."""
    if not res or res.get("state") != "ok":
        return {"error": "No survey result"}
    t = res["tables"]
    if not t:
        return {"error": "There are no elevated tables to send"}
    if len(t) > MAXBLOCKS:
        return {"error": "There are %d tables; Layout takes at most %d. Use wider tables or fewer parts."
                         % (len(t), MAXBLOCKS)}
    return {"blocks": [{"name": b["name"], "rows": b["rows"], "perRow": b["perRow"], "low": lowMm} for b in t]}


def convex_overlap(a, b):
    """Separating-axis test; touching is not overlap."""
    def axes(p):
        o = []
        for i in range(len(p)):
            j = (i + 1) % len(p)
            dx, dy = p[j][0] - p[i][0], p[j][1] - p[i][1]
            l = math.hypot(dx, dy)
            if l > 1e-12:
                o.append([-dy / l, dx / l])
        return o

    for n in axes(a) + axes(b):
        va = [q[0] * n[0] + q[1] * n[1] for q in a]
        vb = [q[0] * n[0] + q[1] * n[1] for q in b]
        if max(va) <= min(vb) + 1e-9 or max(vb) <= min(va) + 1e-9:
            return False
    return True


MON = ["JANUARY", "FEBRUARY", "MARCH", "APRIL", "MAY", "JUNE", "JULY", "AUGUST", "SEPTEMBER", "OCTOBER", "NOVEMBER",
       "DECEMBER"]
MD = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31]


def stamp_text(w):
    m = js_round(w["h"] * 60)
    H = m // 60
    M = m % 60
    ap = "PM" if H >= 12 else "AM"
    h12 = 12 if H % 12 == 0 else H % 12
    return {"date": "%s %s" % (js_str(w["d"]), MON[int(w["m"]) - 1]), "time": "%d:%02d %s" % (h12, M, ap)}


def plan_shade(res, inp, w):
    """Shadows of the obstacles at one date and solar time. Drawn at datum (roof) level; modules are tested on
    their own plane (obstacle top minus the part level and low edge), the same rule as the placement."""
    if not res or res.get("state") != "ok":
        return {"state": "missing", "missing": ["A valid survey result"]}
    miss = []
    m = w.get("m")
    if not (_chk(m, 1, 12) and m == js_round(m) and _chk(w.get("d"), 1, MD[js_round(m) - 1] if _isnum(m) and 1 <= js_round(m) <= 12 else 31)
            and w["d"] == js_round(w["d"])):
        miss.append("Plan date (month and day)")
    if not _chk(w.get("h"), 5, 19):
        miss.append("Plan time (solar hour, 5–19)")
    if miss:
        return {"state": "missing", "missing": miss}
    n = E.day_of_year(int(w["m"]) - 1, int(w["d"]))
    sun = E.sun_pos(inp["lat"], n, w["h"])
    out = {"state": "ok", "sun": sun, "when": w, "stamp": stamp_text(w), "night": sun["alt"] <= 0.5, "shadows": [],
           "shaded": 0, "total": 0, "perTable": [], "flushNote": False}
    tabs = []
    for pt in res["parts"]:
        if pt["kind"] == "flush":
            if pt["modules"]:
                out["flushNote"] = True
            continue
        for t in pt["tables"]:
            tabs.append({"t": t, "lvl": pt.get("level") or 0, "hit": 0, "cells": set()})
    for x in tabs:
        out["total"] += x["t"]["modules"]
    if not out["night"]:
        for o in res["obstacles"]:
            en = [sheet_to_en(q, res["top"]) for q in o["poly"]]
            if o["h"] > 0:
                out["shadows"].append([en_to_sheet(q, res["top"]) for q in shadow_hull(en, o["h"], [sun], o["base"])])
            for x in tabs:
                zp = x["lvl"] + res["lowMm"] / 1000
                hr = o["h"] - zp
                if not hr > 0:
                    continue
                z = [en_to_sheet(q, res["top"]) for q in shadow_hull(en, hr, [sun], (o.get("base") or 0) - zp)]
                for ci, c in enumerate(x["t"]["cells"]):
                    if ci not in x["cells"] and convex_overlap(c, z):
                        x["cells"].add(ci)
    for x in tabs:
        h = len(x["cells"])
        x["hit"] = h
        out["shaded"] += h
        out["perTable"].append({"name": x["t"]["name"], "modules": x["t"]["modules"], "shaded": h})
    return out


def project(p, theta, el):
    t = theta * RAD
    e = el * RAD
    xr = p[0] * math.cos(t) + p[1] * math.sin(t)
    yr = -p[0] * math.sin(t) + p[1] * math.cos(t)
    return {"x": xr, "y": -(p[2] * math.cos(e) + yr * math.sin(e)), "d": yr}


def iso_model(res, inp, ps, theta, el, stm=None):
    """Isometric model: 3D points (sheet x, y, height z in metres) -> screen; faces sorted far to near."""
    faces, floors, shadows, lines, members = [], [], [], [], []
    for p in inp["parts"]:
        if p.get("use") is False:
            continue
        lv = p.get("level") or 0
        floors.append({"pts": [[q[0], q[1], lv] for q in part_rect(p)], "kind": "floor"})
    if ps and ps.get("state") == "ok":
        for z in ps["shadows"]:
            shadows.append({"pts": [[q[0], q[1], 0] for q in z], "kind": "shadow"})
    for o in res["obstacles"]:
        Pp = o["poly"]
        n = len(Pp)
        z0 = o["base"] if o["base"] > 0 else 0
        if not o["h"] > 0:
            continue
        for i in range(n):
            a, b = Pp[i], Pp[(i + 1) % n]
            faces.append({"pts": [[a[0], a[1], z0], [b[0], b[1], z0], [b[0], b[1], o["h"]], [a[0], a[1], o["h"]]],
                          "kind": "obsSide", "shade": .5 + .25 * abs(math.sin(math.atan2(b[1] - a[1], b[0] - a[0])))})
        faces.append({"pts": [[q[0], q[1], o["h"]] for q in Pp], "kind": "obsTop", "name": o["name"], "h": o["h"]})
    for pt in res["parts"]:
        for t in pt["tables"]:
            c = t["corners"]
            for z in ([c[0], t["zBack"]], [c[1], t["zBack"]], [c[2], t["zFront"]], [c[3], t["zFront"]]):
                lines.append({"pts": [[z[0][0], z[0][1], t["level"]], [z[0][0], z[0][1], z[1]]], "kind": "post"})
            for ci, cl in enumerate(t["cells"]):
                zz = t["cellZ"][ci]
                faces.append({"pts": [[cl[0][0], cl[0][1], zz[0]], [cl[1][0], cl[1][1], zz[0]],
                                      [cl[2][0], cl[2][1], zz[1]], [cl[3][0], cl[3][1], zz[1]]],
                              "kind": "module", "table": t["name"]})
    for pt in res["parts"]:                      # flush parts: count only, drawn flat at part level
        if pt["kind"] != "flush":
            continue
        for c in pt["cells"]:
            faces.append({"pts": [[q[0], q[1], pt.get("level") or 0] for q in c], "kind": "module", "table": pt["name"]})
    if stm and stm.get("state") == "ok":
        for t in stm["tables"]:
            for m in t["members"]:
                members.append({"pts": [m["a"], m["b"]], "role": m["role"], "kind": m["kind"]})
    for arr in (floors, shadows, faces, lines, members):
        for it in arr:
            it["sp"] = [project(q, theta, el) for q in it["pts"]]
            it["depth"] = sum(q["d"] for q in it["sp"]) / len(it["sp"])
    faces.sort(key=lambda a: -a["depth"])
    return {"floors": floors, "shadows": shadows, "faces": faces, "lines": lines, "members": members}
