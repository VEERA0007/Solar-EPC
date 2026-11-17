"""EPC STAAD export (port of epc-staad.js): writes one analysed block as a STAAD.Pro command file (.std)
from the same model the Analysis tab solved. Units: metre, kN. Global axes: X, Y horizontal, Z up."""
import re

from . import analysis as E
from .jsnum import js_str

LC = [["DL", "Dead", "1 DL: dead load of modules and structure (global kN/m on purlins)"],
      ["LL", "Live", "2 LL: roof live load"],
      ["WLd", "Wind", "3 WLd: wind down, normal to the slope"],
      ["WLu", "Wind", "4 WLu: wind uplift, normal to the slope"],
      ["WLx", "Wind", "5 WLx: wind along the rows (+X)"]]


def num(v):
    s = "%.9g" % (0 if abs(v) < 1e-12 else v)
    return js_str(float(s))


def clean(t):
    s = re.sub(r"[^A-Za-z0-9 _.\-]", " ", str(t or "block"))
    return re.sub(r"\s+", " ", s).strip()


def build(run, title):
    B = E.build(run["c"], run["P"])
    m = B["model"]
    o = []

    def line(s):
        o.append(s)

    def note(t):
        cur = "*"
        for x in t.split(" "):
            if len(cur) + len(x) + 1 > 76:
                o.append(cur)
                cur = "*"
            cur += " " + x
        o.append(cur)

    def wrap(ids, tail=None):
        # STAAD lines end with '-' to continue; keep them under the 79 column input width
        cur = ""
        out = []
        for t in ids + ([tail] if tail else []):
            if len(cur) + len(str(t)) + 3 > 70:
                out.append(cur + " -")
                cur = ""
            cur += (" " if cur else "") + str(t)
        out.append(cur)
        for s in out:
            line(s)

    line("STAAD SPACE " + clean(title))
    note("GenSolar Pro - EPC Engineering export. PRELIMINARY: generated from the Analysis tab model; not approved.")
    note("Units m, kN. Global Z is up. Members are exported with BETA 0: after opening, check Local Axes and that the "
         "section depth lies in the intended plane.")
    note("Section properties are gross (AX, IX, IY, IZ). The Analysis tab uses effective-width properties for thin-wall "
         "boxes, so STAAD results will differ slightly.")
    note("The Analysis tab design checks (IS 800 / IS 801 members, anchors) are not exported; run your own code check "
         "in STAAD.")
    line("START JOB INFORMATION")
    line("ENGINEER NAME GenSolar Pro")
    line("END JOB INFORMATION")
    line("INPUT WIDTH 79")
    line("SET Z UP")
    line("UNIT METER KN")
    line("JOINT COORDINATES")
    for k, p in enumerate(m["nodes"]):
        line("%d %s %s %s;" % (k + 1, num(p[0]), num(p[1]), num(p[2])))
    line("MEMBER INCIDENCES")
    for k, e in enumerate(m["members"]):
        line("%d %d %d;" % (k + 1, e["a"] + 1, e["b"] + 1))
    tr = [k + 1 for k, e in enumerate(m["members"]) if e["type"] == "truss"]      # truss members carry axial force only
    if tr:
        line("MEMBER TRUSS")
        wrap(tr)
    line("MEMBER PROPERTY")
    groups = {}
    order = []
    for k, e in enumerate(m["members"]):
        s = e["sec"]
        key = "|".join(js_str(v) for v in (s["A"], s["J"], s["Iy"], s["Iz"]))
        if key not in groups:
            groups[key] = {"sec": s, "ids": [], "kinds": {}}
            order.append(key)
        groups[key]["ids"].append(k + 1)
        groups[key]["kinds"][B["mem"][k]["kind"]] = 1
    for key in order:
        g = groups[key]
        s = g["sec"]
        size = ""
        if s.get("b"):
            size = " %dx%dx%s mm" % (E._round(s["b"] * 1000), E._round(s["h"] * 1000), js_str(s["t"] * 1000))
        line("* " + ", ".join(g["kinds"].keys()) + size)
        wrap(g["ids"], "PRIS AX %s IX %s IY %s IZ %s" % (num(s["A"]), num(s["J"]), num(s["Iy"]), num(s["Iz"])))
    line("CONSTANTS")
    line("E 2.0E8 ALL")
    line("POISSON 0.3 ALL")
    line("DENSITY 78.5 ALL")
    line("ALPHA 1.2E-5 ALL")
    line("SUPPORTS")
    pin = []
    fix = []
    for n in sorted(m["supports"]):
        f = m["supports"][n]
        (fix if (f[3] or f[4] or f[5]) else pin).append(int(n) + 1)
    if pin:
        wrap(pin, "PINNED")
    if fix:
        wrap(fix, "FIXED")
    for k, c in enumerate(LC):
        line("LOAD %d LOADTYPE %s TITLE %s" % (k + 1, c[1], c[0]))
        rows = []
        udl = m["cases"][c[0]]["udl"]
        for mi in sorted(udl):
            w = udl[mi]
            for j, ax in enumerate(("GX", "GY", "GZ")):
                if abs(w[j]) > 1e-12:
                    rows.append("%d UNI %s %s" % (mi + 1, ax, num(w[j])))
        if rows:
            line("MEMBER LOAD")
            for r in rows:
                line(r)
    n = 10
    for cb in run["ULS"] + run["SLS"]:
        n += 1
        line("LOAD COMBINATION %d %s" % (n, clean(cb["name"])))
        parts = ["%d %s" % (k + 1, num(cb["f"][c[0]])) for k, c in enumerate(LC) if cb["f"].get(c[0])]
        line(" ".join(parts))
    note("First-order analysis. The Analysis tab also runs second-order (P-Delta) on the ultimate combinations; repeat "
         "that in STAAD if required.")
    line("PERFORM ANALYSIS")
    line("FINISH")
    return "\n".join(o) + "\n"
