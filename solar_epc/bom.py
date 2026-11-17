"""EPC Fabrication BOM calculation (port of the calculation part of epc-bom.js).

The analysed structure listed the way a fabricator writes it. Every piece comes from the analysis model
(analysis.piece_rows), so the BOM cannot differ from what was checked. PRELIMINARY: not approved until a
structural engineer signs off.
"""
import math

from . import analysis as Eng
from .jsnum import js_round, js_str, parse_float, to_fixed

DENS = 7.85e-6          # kg per mm3 = 7850 kg/m3


def mm(x):
    """m to mm, to 0.01 mm (removes float noise such as 76.10000000000001)."""
    return js_round(x * 1e5) / 100


def r2(x):
    return js_round(x * 100 + 1e-9) / 100


def f2(x):
    return to_fixed(r2(x), 2)


def sec_text(s):
    if s["type"] == "CHS":
        return "%sx%s mm ROUND PIPE" % (js_str(mm(s["b"])), js_str(mm(s["t"])))
    a = mm(s["b"])
    h = mm(s["h"])
    return "%sx%sx%s mm BOX PIPE" % (js_str(max(a, h)), js_str(min(a, h)), js_str(mm(s["t"])))


def kg_per_mm(s):
    """kg per mm of length. Box pipe: the fabricator's convention, sharp corners, t x (2(b+h) - 4t).
    Round pipe: exact annulus, pi x t x (D - t)."""
    t = mm(s["t"])
    b = mm(s["b"])
    if s["type"] == "CHS":
        return math.pi * t * (b - t) * DENS
    return t * (2 * (b + mm(s["h"])) - 4 * t) * DENS


def kg_per_m(s):
    return kg_per_mm(s) * 1000


def plate_kg(w, d, t):
    return w * d * t * DENS


def kwp_text(wp):
    """Total kWp to 2 decimals, rounded half up on whole watts (39 975 Wp is 39.98, not 39.97)."""
    return to_fixed(js_round(wp / 10 + 1e-9) / 100, 2)


def title_text(rev, wp, name):
    return "%s_%s_BOM_%s" % (rev or "R0", kwp_text(wp), str(name or "").upper())


def _pos(v):
    return isinstance(v, (int, float)) and not isinstance(v, bool) and v > 0


def structure(run, plate, stock):
    """One structure (Layout block). run = the analysis result of that block."""
    rows = []
    tot = 0.0
    sr = 0
    last = None
    cols = 0
    for o in Eng.piece_rows(run):
        t = o["len"] * o["qty"]
        w = t * kg_per_mm(o["sec"])
        first = o["part"] != last
        if first:
            sr += 1
        last = o["part"]
        tot += w
        if o["kind"] == "column":
            cols += o["qty"]
        rows.append({"sr": sr if first else 0, "part": o["part"], "desc": o["desc"], "sec": sec_text(o["sec"]),
                     "len": o["len"], "qty": o["qty"], "tot": t, "wt": w, "long": bool(stock and stock > 0 and o["len"] > stock)})
    pl = None
    if plate and _pos(plate.get("w")) and _pos(plate.get("d")) and _pos(plate.get("t")):
        pl = {"sr": sr + 1, "part": "BASE PLATE", "desc": "BASE PLATE",
              "sec": "%sx%sx%smm Plate" % (js_str(plate["w"]), js_str(plate["d"]), js_str(plate["t"])), "len": None,
              "qty": cols, "tot": None, "wt": cols * plate_kg(plate["w"], plate["d"], plate["t"])}
        tot += pl["wt"]
    c = run["c"]
    return {"name": c["b"].get("name") or "Block", "mods": c["rows"] * c["per"], "rows": rows, "plate": pl,
            "cols": cols, "total": tot}


def walkway(S, sec, stock):
    """Access walkway: project level in the Layout (S.walk), so it is its own table. Rails and U-supports are not in
    the Layout cut list or the analysis; sizes follow the reference BOM."""
    w = (S or {}).get("walk")
    if not w or w.get("on") != "1":
        return None
    Lr = parse_float(w.get("len"))
    if not Lr > 0:
        return None
    L = js_round(Lr)
    sup = math.ceil(Lr / max(1000, S["frameSpacing"])) + 1
    rows = []
    tot = 0.0
    sr = 0

    def add(part, desc, s, ln, qty, first):
        nonlocal tot, sr
        t = ln * qty
        wt = t * kg_per_mm(s)
        tot += wt
        if first:
            sr += 1
        rows.append({"sr": sr if first else 0, "part": part, "desc": desc, "sec": sec_text(s), "len": ln, "qty": qty,
                     "tot": t, "wt": wt, "long": bool(stock and stock > 0 and ln > stock)})

    add("WALKWAY PURLIN", "WALKWAY PURLIN", sec["pur"], L, 2, True)
    for i, ln in enumerate((595, 500, 697)):
        add("WALKWAY", "WALKWAY SUPPORT - %d" % (i + 1), sec["brc"], ln, sup, i == 0)
    return {"name": "Walkway", "rows": rows, "plate": None, "total": tot, "sup": sup, "L": L}


def build(S, runs, o):
    """o = {rev, name, mat, plate:{w,d,t}, stock}; runs[i] = analysis result of Layout block i."""
    blocks = []
    wp = 0.0
    total = 0.0
    first = None
    m = (S.get("module") or {}).get("wp")
    wpm = parse_float(m)
    wpm = wpm if wpm == wpm and wpm != 0 else 0
    for i, b in enumerate(S["blocks"]):
        r = runs[i] if i < len(runs) else None
        if not r:
            continue
        if not first:
            first = r
        x = structure(r, o.get("plate"), o.get("stock"))
        blocks.append(x)
        total += x["total"]
        wp += x["mods"] * wpm
    wk = walkway(S, first["sec"], o.get("stock")) if first else None
    if wk:
        total += wk["total"]
    return {"blocks": blocks, "walk": wk, "total": total, "wp": wp, "mods": sum(b["mods"] for b in blocks),
            "title": title_text(o.get("rev"), wp, o.get("name")), "mat": o.get("mat") or "HDGI"}


def _cell(c):
    if c is None:
        return ""
    if isinstance(c, bool):
        return "true" if c else "false"
    if isinstance(c, (int, float)):
        return js_str(c)
    c = str(c)
    if any(ch in c for ch in '",\n'):
        return '"' + c.replace('"', '""') + '"'
    return c


def csv_of(res):
    out = [["Block", "Sr. No.", "Parts Name", "Parts Description", "Cross Section (mm)", "Length (mm)", "Material",
            "No of Parts", "Total Length (mm)", "Total weight (kg)"]]

    def tab(t):
        for r in t["rows"]:
            out.append([t["name"], r["sr"] or "", r["part"] if r["sr"] else "", r["desc"], r["sec"], r["len"], res["mat"],
                        r["qty"], r["tot"], r2(r["wt"])])
        if t.get("plate"):
            p = t["plate"]
            out.append([t["name"], p["sr"], p["part"], p["desc"], p["sec"], "", res["mat"], p["qty"], "", r2(p["wt"])])
        out.append([t["name"], "", "", "", "", "", "", "", "TOTAL WEIGHT (kg)", r2(t["total"])])

    for b in res["blocks"]:
        tab(b)
    if res.get("walk"):
        tab(res["walk"])
    out.append(["PROJECT " + res["title"], "", "", "", "", "", "", "", "TOTAL WEIGHT (kg)", r2(res["total"])])
    return "\n".join(",".join(_cell(c) for c in r) for r in out)
