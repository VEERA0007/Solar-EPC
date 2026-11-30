"""One call from a project description to a complete preliminary design.

    evaluate(project) -> {state, summary, survey, wind, design, blocks, bom, notes, ...}

Steps (the same order an engineer follows): roof survey and module placement -> Layout blocks -> IS 875-3 wind
pressure and IS 800 member checks -> automatic section sizing (smallest ladder step whose frame passes) ->
3D frame analysis per block -> fabrication BOM. Everything is PRELIMINARY: a structural engineer must verify it.
"""
import math

from . import analysis, auto, bom, struct3d, survey, wind

DISCLAIMER = ("PRELIMINARY: every wind coefficient and section is an estimate until a qualified structural "
              "engineer confirms it. Nothing here is approved for construction.")

# Defaults the engineer can override in project["wind"] / project["structure"] / project["loads"].
WIND_DEFAULTS = {"k1": 1.0, "k3": 1.0, "k4": 1.0, "Kd": 0.9, "Ka": 1.0, "Kc": 1.0,
                 "cUpF": 1.0, "cUpE": 1.5, "cDn": 0.8, "cLong": 0.3, "terrain": 2}
LOAD_DEFAULTS = {"strKn": 0.1, "llKn": 0.5, "modKg": 27.5}
STRUCT_DEFAULTS = {"fy": 250.0, "lim": 180.0, "nPur": 2, "frameSpacingMm": 2661.0, "colSpacingMm": 2916.0,
                   "colInsetMm": 300.0, "rafterOvhMm": 100.0, "purlinOvhMm": 100.0, "stockMm": 6000.0,
                   "base": "Pinned", "bclass": "b", "tieFrac": 0.6, "brcFrac": 0.75, "swayLim": 150.0}
MODULE_DEFAULTS = {"lengthMm": 2278.0, "widthMm": 1134.0, "watt": 550.0, "portrait": True}
ARRAY_DEFAULTS = {"azimuthDeg": 180.0, "gapMm": 20.0, "rows": 2, "lowEdgeMm": 600.0, "setbackM": 0.5,
                  "clearanceM": 0.5, "rowGapM": 0.0, "sheetTopDeg": 0.0, "sunWindow": [9, 15]}


def _num(x, default=None):
    try:
        v = float(x)
    except (TypeError, ValueError):
        return default
    return v if math.isfinite(v) else default


def clean(o):
    """JSON-safe copy: NaN / +-Infinity become None, tuples become lists, numpy scalars become Python numbers."""
    if isinstance(o, dict):
        return {str(k): clean(v) for k, v in o.items() if not (isinstance(k, str) and k.startswith("_"))}
    if isinstance(o, (list, tuple)):
        return [clean(v) for v in o]
    if hasattr(o, "item") and not isinstance(o, (str, bytes)):
        try:
            o = o.item()
        except Exception:
            return None
    if isinstance(o, float) and not math.isfinite(o):
        return None
    return o


def merged(defaults, given):
    out = dict(defaults)
    for k, v in (given or {}).items():
        if v is not None:
            out[k] = v
    return out


def validate(p):
    """List of what is missing or out of range (empty when the project can be evaluated)."""
    miss = []
    loc = p.get("location") or {}
    lat, lon = _num(loc.get("lat")), _num(loc.get("lon"))
    if lat is None or not (6 <= lat <= 37.5):
        miss.append("Latitude (inside India, 6 to 37.5)")
    if lon is None or not (68 <= lon <= 98):
        miss.append("Longitude (inside India, 68 to 98)")
    b = _num(p.get("buildingHeightM"))
    if b is None or b <= 0:
        miss.append("Building height to roof (m)")
    if not p.get("parts"):
        miss.append("At least one roof part on the survey sheet")
    m = merged(MODULE_DEFAULTS, p.get("module"))
    if not (_num(m["lengthMm"], 0) >= 500 and _num(m["widthMm"], 0) >= 500):
        miss.append("Module length and width (mm)")
    if not (_num(m["watt"], 0) >= 100):
        miss.append("Module rating (Wp)")
    t = _num((p.get("array") or {}).get("tiltDeg"))
    if t is not None and not (0 <= t <= 60):
        miss.append("Array tilt (0 to 60 degrees)")
    return miss


def survey_input(p):
    m = merged(MODULE_DEFAULTS, p.get("module"))
    a = merged(ARRAY_DEFAULTS, p.get("array"))
    lat = _num(p["location"]["lat"])
    tilt = _num(a.get("tiltDeg"))
    if tilt is None:
        tilt = auto.tilt_for(lat)
    return {"top": _num(a["sheetTopDeg"], 0.0), "lat": lat, "az": _num(a["azimuthDeg"], 180.0), "tilt": tilt,
            "mod": {"l": m["lengthMm"] / 1000.0, "w": m["widthMm"] / 1000.0, "wp": m["watt"], "port": bool(m["portrait"])},
            "gapMm": _num(a["gapMm"], 20.0), "rows": int(a["rows"]), "lowMm": _num(a["lowEdgeMm"], 600.0),
            "sb": _num(a["setbackM"], 0.5), "cl": _num(a["clearanceM"], 0.5), "rg": _num(a["rowGapM"], 0.0),
            "window": list(a["sunWindow"]), "shade": {"mode": "crit"},
            "parts": p.get("parts") or [], "obs": p.get("obstacles") or []}


def wind_inputs(p, sec_pur, sec_raf, bolt):
    """The v dict the wind and analysis engines read, from the project plus the current section choice."""
    loc = p["location"]
    w = merged(WIND_DEFAULTS, p.get("wind"))
    ld = merged(LOAD_DEFAULTS, p.get("loads"))
    st = merged(STRUCT_DEFAULTS, p.get("structure"))
    vb = _num(w.get("Vb"))
    notes = []
    if vb is None:
        ws = auto.wind_speed(loc["lat"], loc["lon"])
        vb = ws["vb"]
        notes.append("Basic wind speed %.0f m/s is an ESTIMATE (%s); enter your IS 875-3 value." % (vb, ws.get("note") or
                     "highest value among listed cities within 150 km, nearest %s" % ws.get("city")))
    h = _num(p.get("buildingHeightM")) + _num(p.get("parapetM"), 1.0)
    k2 = _num(w.get("k2"))
    if k2 is None:
        k2 = auto.k2(h, int(w["terrain"]))
        if k2 is None or not math.isfinite(k2):
            k2 = 1.17
            notes.append("k2 set to 1.17 (height outside the 10 to 50 m table range); confirm.")
        else:
            notes.append("k2 = %.3f interpolated from the terrain-category table; confirm." % k2)
    v = {"Vb": vb, "k1": w["k1"], "k2": k2, "k3": w["k3"], "k4": w["k4"], "Kd": w["Kd"], "Ka": w["Ka"], "Kc": w["Kc"],
         "cUpF": w["cUpF"], "cUpE": w["cUpE"], "cDn": w["cDn"], "cLong": w["cLong"],
         "modKg": ld["modKg"], "strKn": ld["strKn"], "llKn": ld["llKn"], "nPur": st["nPur"],
         "fy": st["fy"], "lim": st["lim"],
         "pType": "RHS", "pb": sec_pur[0], "ph": sec_pur[1], "pt": sec_pur[2],
         "rType": "RHS", "rb": sec_raf[0], "rh": sec_raf[1], "rt": sec_raf[2],
         "nb": bolt["n"], "tcap": bolt["tcap"], "vcap": bolt["vcap"]}
    return v, notes


def wind_check(p, v):
    """The Wind & Structure calculation: pressure, loads, purlin / rafter / anchor checks."""
    st = merged(STRUCT_DEFAULTS, p.get("structure"))
    m = merged(MODULE_DEFAULTS, p.get("module"))
    a = merged(ARRAY_DEFAULTS, p.get("array"))
    tilt = survey_input(p)["tilt"]
    beta = math.radians(tilt)
    depth_m = (m["lengthMm"] if m["portrait"] else m["widthMm"]) / 1000.0
    area = m["lengthMm"] * m["widthMm"] / 1e6
    w = wind.wind_pressure(v)
    pd = w["pd"] / 1000.0
    wu = pd * max(v["cUpF"], v["cUpE"])
    wd = pd * v["cDn"]
    wx = pd * v["cLong"]
    q = {"dead": v["modKg"] * 9.81 / 1000.0 / area + v["strKn"], "live": v["llKn"]}
    s = (depth_m + a["gapMm"] / 1000.0) / v["nPur"]
    Lp = st["frameSpacingMm"] / 1000.0
    Lr = (st["colSpacingMm"] / 1000.0) / math.cos(beta)
    ls = wind.load_sets(q, beta, wd, wu)
    pur = wind.member_check({"b": v["pb"], "h": v["ph"], "t": v["pt"], "circ": False}, v["fy"], Lp, s, ls, v["lim"], True)
    raf = wind.member_check({"b": v["rb"], "h": v["rh"], "t": v["rt"], "circ": False}, v["fy"], Lr, st["frameSpacingMm"] / 1000.0, ls, v["lim"], False)
    if pur.get("error") or raf.get("error"):
        return {"state": "missing", "fails": [pur.get("error") or raf.get("error")]}
    anc = wind.anchors(q, beta, wu, st["frameSpacingMm"] / 1000.0, Lr, v["nb"], v["tcap"], v["vcap"])
    fails = []
    for name, mm in (("Purlin", pur), ("Rafter", raf)):
        if mm.get("slender"):
            fails.append(name + " section is slender (not covered by this check)")
        if mm["maxUtil"] > 1:
            fails.append("%s bending utilisation %.2f > 1" % (name, mm["maxUtil"]))
        if mm["maxShear"] > 1:
            fails.append("%s shear utilisation %.2f > 1" % (name, mm["maxShear"]))
        if mm["defl"] > mm["deflLimit"]:
            fails.append("%s deflection %.1f mm > %.1f mm" % (name, mm["defl"], mm["deflLimit"]))
    if anc["util"] > 1:
        fails.append("Anchor bolts utilisation %.2f > 1" % anc["util"])
    return {"state": "fail" if fails else "pass", "fails": fails, "beta": beta, "tiltDeg": tilt, "w": w,
            "pd": pd, "wu": wu, "wd": wd, "wx": wx, "q": q, "s": s, "Lp": Lp, "Lr": Lr, "pur": pur, "raf": raf,
            "anc": anc, "areaM2": area}


def frame_inputs(p, sec_col, sec_brc):
    st = merged(STRUCT_DEFAULTS, p.get("structure"))
    return {"colType": "CHS", "colB": sec_col[0], "colT": sec_col[1], "colH": None,
            "brcType": "CHS", "brcB": sec_brc[0], "brcT": sec_brc[1], "brcH": None,
            "base": st["base"], "K": 1, "bclass": st["bclass"], "tieFrac": st["tieFrac"], "brcFrac": st["brcFrac"],
            "swayLim": st["swayLim"]}


def layout_S(p, res, blocks):
    st = merged(STRUCT_DEFAULTS, p.get("structure"))
    m = merged(MODULE_DEFAULTS, p.get("module"))
    return {"module": {"len": m["lengthMm"], "wid": m["widthMm"], "orient": "portrait" if m["portrait"] else "landscape",
                       "wp": m["watt"]},
            "gap": merged(ARRAY_DEFAULTS, p.get("array"))["gapMm"], "tilt": res["tilt"],
            "frameSpacing": st["frameSpacingMm"], "colSpacingH": st["colSpacingMm"], "colInset": st["colInsetMm"],
            "rafterOvh": st["rafterOvhMm"], "purlinOvh": st["purlinOvhMm"], "stock": st["stockMm"],
            "blocks": blocks, "walk": {"on": "1", "len": 7545}}


def run_blocks(S, W, I, cache):
    runs = []
    for i, b in enumerate(S["blocks"]):
        key = (b["rows"], b["perRow"], b["low"])
        if key not in cache:
            cache[key] = analysis.analyse(S, i, W, I)
        runs.append(cache[key])
    return runs


def try_level(p, S, res, pur, raf, col, brc, bolt):
    v, notes = wind_inputs(p, pur, raf, bolt)
    wc = wind_check(p, v)
    W = None
    if wc["state"] == "missing":
        return {"ok": False, "wind": wc, "runs": [], "v": v, "notes": notes}
    W = {"L": {"tilt": res["tilt"]}, "v": v, "s": wc["s"], "q": wc["q"], "wd": wc["wd"], "wu": wc["wu"], "wx": wc["wx"]}
    I = frame_inputs(p, col, brc)
    runs = run_blocks(S, W, I, {})
    ok = wc["state"] == "pass" and all(r.get("state") == "pass" for r in runs)
    return {"ok": ok, "wind": wc, "runs": runs, "v": v, "notes": notes, "I": I, "W": W}


def summarise_block(S, i, r):
    b = S["blocks"][i]
    if r.get("error"):
        return {"name": b["name"], "rows": b["rows"], "perRow": b["perRow"], "state": "error", "error": r["error"]}
    um = r.get("umaxAt") or {}
    sw = r.get("sway") or {}
    return {"name": b["name"], "rows": b["rows"], "perRow": b["perRow"], "state": r["state"], "fails": r["fails"],
            "warnings": r["warn"], "maxMemberUtilisation": max(r["elUtil"] or [0]),
            "maxDisplacementMm": r["umax"] * 1000.0, "displacementCombo": um.get("combo"),
            "swayMm": sw.get("val"), "swayLimitMm": sw.get("lim"), "swayUtilisation": sw.get("util"),
            "nodes": r["nNodes"], "members": r["nMembers"],
            "columns": r["c"]["nCol"], "frames": r["c"]["nRaf"], "rafterLenMm": r["c"]["rafterLen"],
            "purlinLenMm": r["c"]["purlinLen"]}


def evaluate(p, fixed_level=None):
    """Full preliminary design for project p (see README for the JSON shape)."""
    miss = validate(p)
    if miss:
        return clean({"state": "missing", "missing": miss, "disclaimer": DISCLAIMER})
    sin = survey_input(p)
    res = survey.calc(sin)
    if res.get("state") != "ok":
        return clean({"state": res.get("state", "error"), "missing": res.get("warnings", []), "survey": res,
                      "disclaimer": DISCLAIMER})
    lb = survey.layout_blocks(res, sin["lowMm"])
    if "blocks" not in lb:
        return clean({"state": "missing", "missing": [lb.get("error", "The roof layout could not be turned into tables.")],
                      "survey": res, "disclaimer": DISCLAIMER})
    blocks = lb["blocks"]
    if not blocks:
        return clean({"state": "missing", "missing": ["No elevated tables fit the roof parts; check sizes and setbacks"],
                      "survey": res, "disclaimer": DISCLAIMER})
    S = layout_S(p, res, blocks)
    LAD, BOLTS = auto.LAD, auto.BOLTS
    nL = len(LAD["pur"])
    big = BOLTS[-1]

    def bolt_of(bo):
        bt = auto.bolt(bo[0], "4.6")
        return {"d": bo[0], "n": bo[1], "tcap": bt["tcap"], "vcap": bt["vcap"]}

    chosen = None
    tried = []
    levels = [fixed_level] if fixed_level is not None else range(nL)
    for L in levels:
        pur, raf, col, brc = LAD["pur"][L], LAD["raf"][L], LAD["col"][L], LAD["brc"][L]
        bo = big
        t = try_level(p, S, res, pur, raf, col, brc, bolt_of(bo))
        tried.append({"level": L, "pass": t["ok"]})
        if t["ok"]:
            for k in range(len(BOLTS) - 1):
                t2 = try_level(p, S, res, pur, raf, col, brc, bolt_of(BOLTS[k]))
                if t2["ok"]:
                    t, bo = t2, BOLTS[k]
                    break
            chosen = (L, t, bo)
            break
        chosen = (L, t, bo)           # keep the last (heaviest) trial so the failure can be reported
    L, t, bo = chosen
    pur, raf, col, brc = LAD["pur"][L], LAD["raf"][L], LAD["col"][L], LAD["brc"][L]
    notes = list(t.get("notes", []))
    notes.append("Sections chosen by automatic sizing: smallest ladder step whose checks pass." if t["ok"] else
                 "No ladder step passed; the heaviest tried is shown with its failures.")
    out = {"state": "pass" if t["ok"] else "fail", "disclaimer": DISCLAIMER, "notes": notes, "tried": tried,
           "design": {"level": L, "levels": nL,
                      "purlin": {"type": "RHS", "b": pur[0], "h": pur[1], "t": pur[2]},
                      "rafter": {"type": "RHS", "b": raf[0], "h": raf[1], "t": raf[2]},
                      "column": {"type": "CHS", "d": col[0], "t": col[1]},
                      "brace": {"type": "CHS", "d": brc[0], "t": brc[1]},
                      "bolt": bolt_of(bo), "fy": t["v"]["fy"]},
           "wind": t["wind"], "blocks": [summarise_block(S, i, r) for i, r in enumerate(t["runs"])],
           "summary": {"modules": res["modules"], "tableModules": res["tableModules"], "flushModules": res["flushModules"],
                       "kwp": res["kwp"], "tiltDeg": res["tilt"], "pitchM": res.get("pitch"), "tables": len(res["tables"]),
                       "layoutBlocks": len(blocks)},
           "survey": res}
    if t["runs"] and all(not r.get("error") for r in t["runs"]):
        o = {"rev": "R0", "name": p.get("name") or "Project", "mat": "HDGI",
             "plate": {"w": 150, "d": 150, "t": 6}, "stock": S["stock"]}
        rb = bom.build(S, t["runs"], o)
        out["bom"] = {"result": rb, "csv": bom.csv_of(rb), "totalKg": rb["total"], "title": rb["title"]}
        out["_runs"] = t["runs"]            # kept for exports; stripped before the API sends the answer
        out["_S"] = S
    try:
        out["structure"] = structure(p, res, sin, out["design"])
    except Exception as e:              # the drawing of the frame must never take the design down
        out["structure"] = None
        out["notes"].append("The 3D frame could not be built: %s" % e)
    return out


ROLE_ORDER = ["col", "raf", "pur", "brc"]


def structure(p, res, sin, design):
    """The real steel members of every table, in sheet coordinates (metres): [role, x1, y1, z1, x2, y2, z2] per member,
    role 0 column, 1 rafter, 2 purlin, 3 brace or tie. Same builder the analysis uses."""
    st = merged(STRUCT_DEFAULTS, p.get("structure"))
    d = design
    cfg = {"S": {"frameSpacing": st["frameSpacingMm"], "colSpacingH": st["colSpacingMm"], "colInset": st["colInsetMm"],
                 "rafterOvh": st["rafterOvhMm"], "purlinOvh": st["purlinOvhMm"]},
           "sec": {"pur": analysis.section("RHS", d["purlin"]["b"], d["purlin"]["h"], d["purlin"]["t"]),
                   "raf": analysis.section("RHS", d["rafter"]["b"], d["rafter"]["h"], d["rafter"]["t"]),
                   "col": analysis.section("CHS", d["column"]["d"], None, d["column"]["t"]),
                   "brc": analysis.section("CHS", d["brace"]["d"], None, d["brace"]["t"])},
           "labels": {"pur": "RHS %gx%gx%g" % (d["purlin"]["b"], d["purlin"]["h"], d["purlin"]["t"]),
                      "raf": "RHS %gx%gx%g" % (d["rafter"]["b"], d["rafter"]["h"], d["rafter"]["t"]),
                      "col": "CHS %gx%g" % (d["column"]["d"], d["column"]["t"]),
                      "brc": "CHS %gx%g" % (d["brace"]["d"], d["brace"]["t"])},
           "fixed": False, "tieFrac": st["tieFrac"], "brcFrac": st["brcFrac"]}
    m = struct3d.members(res, sin, cfg)
    if m.get("state") != "ok":
        return None
    r3 = lambda v: round(float(v), 3)
    tabs = []
    for t in m["tables"]:
        tabs.append({"name": t["name"], "level": t["level"], "members": [
            [ROLE_ORDER.index(x["role"]) if x["role"] in ROLE_ORDER else 3] + [r3(v) for v in x["a"]] + [r3(v) for v in x["b"]]
            for x in t["members"]]})
    return {"tables": tabs, "schedule": m["schedule"], "labels": cfg["labels"], "warnings": m.get("warnings", [])}


def public(out):
    """The answer the API sends: private working data removed, JSON-safe."""
    return clean({k: v for k, v in out.items() if not k.startswith("_")})
