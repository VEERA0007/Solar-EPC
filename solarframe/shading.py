"""Survey near-shading analysis by ray casting.

For every module, a grid of points is traced toward the sun and tested against the obstacle prisms and against
every other module (tilted planes), so obstacle shadows and row-to-row / table-to-table / level-to-level shading
are all included. The shaded fraction of a module is the share of its points in shadow. Beam weighting uses a
simple clear-sky model, not site weather data. Ray tests are vectorised over the sample points of a module.
"""
import math

import numpy as np

from . import shadow as SE
from . import survey as SV
from .jsnum import js_str, to_fixed

RAD = math.pi / 180
DEG = 180 / math.pi
EPS = 1e-6
# Klein's average day of each month, and days per month
KLEIN = [[1, 17], [2, 16], [3, 16], [4, 15], [5, 15], [6, 11], [7, 17], [8, 16], [9, 15], [10, 15], [11, 14], [12, 10]]
MDAYS = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31]


def sun_vec(alt, az):
    ca = math.cos(alt * RAD)
    return [math.sin(az * RAD) * ca, math.cos(az * RAD) * ca, math.sin(alt * RAD)]


def dni(alt):
    """Clear-sky direct normal irradiance (W/m2), Meinel form with Kasten-Young air mass."""
    if alt <= 0:
        return 0
    am = 1 / (math.sin(alt * RAD) + 0.50572 * (alt + 6.07995) ** -1.6364)
    return 1353 * 0.7 ** (am ** 0.678)


def _dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def _sub(a, b):
    return [a[0] - b[0], a[1] - b[1], a[2] - b[2]]


def _cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]


def make_module(P, tab, nu, nv):
    """Module from its four corners [back-left, back-right, front-right, front-left] (EN, height):
    normal pointing up, centre, nu x nv sample points."""
    nm = _cross(_sub(P[1], P[0]), _sub(P[3], P[0]))
    l = math.sqrt(nm[0] ** 2 + nm[1] ** 2 + nm[2] ** 2)
    nm = [nm[0] / l, nm[1] / l, nm[2] / l]
    if nm[2] < 0:
        nm = [-nm[0], -nm[1], -nm[2]]
    c = [(P[0][a] + P[1][a] + P[2][a] + P[3][a]) / 4 for a in range(3)]
    pts = []
    for i in range(nu):
        for j in range(nv):
            u = (i + .5) / nu
            v = (j + .5) / nv
            pts.append([P[0][a] + u * (P[1][a] - P[0][a]) + v * (P[3][a] - P[0][a]) for a in range(3)])
    # three bypass-diode sub-strings run across the module, stacked along its long edge
    lu = math.sqrt(sum((P[1][a] - P[0][a]) ** 2 for a in range(3)))
    lv = math.sqrt(sum((P[3][a] - P[0][a]) ** 2 for a in range(3)))
    band = np.array([min(2, int(3 * ((j if lv >= lu else i)) / (nv if lv >= lu else nu)))
                     for i in range(nu) for j in range(nv)], dtype=int)
    return {"P": P, "n": nm, "c": c, "pts": pts, "_pa": np.array(pts, dtype=float), "_band": band, "tab": tab,
            "zTop": max(P[0][2], P[1][2], P[2][2], P[3][2]), "zBot": min(P[0][2], P[1][2], P[2][2], P[3][2])}


def scene(res, opts=None):
    """Scene from a Survey calc() result."""
    opts = opts or {}
    n = opts.get("n") or 4
    mods = []
    tabs = []
    obs = []
    for ti, tb in enumerate(res["tables"]):
        tinfo = {"name": tb["name"], "part": tb["part"], "level": tb.get("level") or 0, "first": len(mods),
                 "modules": len(tb["cells"])}
        for ci, cl in enumerate(tb["cells"]):
            zz = tb["cellZ"][ci]
            P = []
            for k, q in enumerate(cl):
                en = SV.sheet_to_en(q, res["top"])
                P.append([en[0], en[1], zz[0] if k < 2 else zz[1]])
            mods.append(make_module(P, ti, n, n))
        tabs.append(tinfo)
    for o in res["obstacles"]:
        if not o["h"] > 0 or str(o.get("name") or "").strip().lower().startswith("walkway"):
            continue                              # a walkway is a keep-out strip on the floor, not a shadow caster
        obs.append({"poly": [SV.sheet_to_en(q, res["top"]) for q in o["poly"]], "base": o["base"] if o["base"] > 0 else 0,
                    "top": o["h"], "name": o["name"]})
    zmax = -1e9
    zmin = 1e9
    for m in mods:
        zmax = max(zmax, m["zTop"])
        zmin = min(zmin, m["zBot"])
    for o in obs:
        zmax = max(zmax, o["top"])
    return {"mods": mods, "tabs": tabs, "obs": obs, "zmax": zmax, "zmin": zmin, "az": res["az"], "tilt": res["tilt"]}


# ---- ray tests (vectorised over points; S is one sun vector) ----
def hits_prism_pts(Pts, S, o):
    """Boolean array: ray P + t S (t > 0) through the vertical prism poly x [base, top]; poly is convex."""
    n = Pts.shape[0]
    if abs(S[2]) < 1e-12:
        return np.zeros(n, dtype=bool)
    a = (o["base"] - Pts[:, 2]) / S[2]
    b = (o["top"] - Pts[:, 2]) / S[2]
    lo = np.minimum(a, b)
    hi = np.maximum(a, b)
    t0 = np.maximum(EPS, lo)
    t1 = np.minimum(1e9, hi)
    alive = t1 >= t0
    poly = o["poly"]
    m = len(poly)
    sg = 0.0
    for i in range(m):
        A, B = poly[i], poly[(i + 1) % m]
        sg += (B[0] - A[0]) * (B[1] + A[1])
    sgn = -1 if sg > 0 else 1
    for i in range(m):
        A, B = poly[i], poly[(i + 1) % m]
        ex, ey = B[0] - A[0], B[1] - A[1]
        nx, ny = ey * sgn, -ex * sgn
        d0 = nx * (Pts[:, 0] - A[0]) + ny * (Pts[:, 1] - A[1])
        dd = nx * S[0] + ny * S[1]
        if abs(dd) < 1e-12:
            alive &= ~(d0 > 0)
            continue
        t = -d0 / dd
        if dd > 0:
            t1 = np.where(t < t1, t, t1)
        else:
            t0 = np.where(t > t0, t, t0)
        alive &= t1 >= t0
    return alive & (t1 >= t0)


def hits_prism(P, S, o):
    return bool(hits_prism_pts(np.array([P], dtype=float), S, o)[0])


def hits_module_pts(Pts, S, m):
    """Boolean array: does the ray from each point toward the sun cross module m's quad."""
    n = Pts.shape[0]
    den = _dot(m["n"], S)
    if abs(den) < 1e-9:
        return np.zeros(n, dtype=bool)
    nv = m["n"]
    P0 = m["P"][0]
    t = ((P0[0] - Pts[:, 0]) * nv[0] + (P0[1] - Pts[:, 1]) * nv[1] + (P0[2] - Pts[:, 2]) * nv[2]) / den
    ok = t > EPS
    x = Pts[:, 0] + t * S[0]
    y = Pts[:, 1] + t * S[1]
    s = np.zeros(n)
    Q = m["P"]
    for i in range(4):
        A, B = Q[i], Q[(i + 1) % 4]
        c = (B[0] - A[0]) * (y - A[1]) - (B[1] - A[1]) * (x - A[0])
        active = np.abs(c) >= 1e-12
        g = np.where(c > 0, 1.0, -1.0)
        ok &= ~(active & (s != 0) & (g != s))
        s = np.where(active & (s == 0), g, s)
    return ok


def hits_module(P, S, m):
    return bool(hits_module_pts(np.array([P], dtype=float), S, m)[0])


def _module_arrays(sc):
    """Normals (M,3) and quads (M,4,3) of every module, cached on the scene (private keys are never sent)."""
    if "_N" not in sc:
        sc["_N"] = np.array([m["n"] for m in sc["mods"]], dtype=float)
        sc["_Q"] = np.array([m["P"] for m in sc["mods"]], dtype=float)
    return sc["_N"], sc["_Q"]


def hits_modules_any(Pts, S, N, Q):
    """Boolean array: does the ray from each point toward the sun cross ANY of the modules (normals N, quads Q)?
    Same test as hits_module_pts, done for all modules at once."""
    n, k = Pts.shape[0], N.shape[0]
    if k == 0:
        return np.zeros(n, dtype=bool)
    den = N @ np.asarray(S, dtype=float)
    valid = np.abs(den) >= 1e-9
    safe = np.where(valid, den, 1.0)
    P0 = Q[:, 0, :]
    t = ((P0[None, :, 0] - Pts[:, 0:1]) * N[None, :, 0] + (P0[None, :, 1] - Pts[:, 1:2]) * N[None, :, 1]
         + (P0[None, :, 2] - Pts[:, 2:3]) * N[None, :, 2]) / safe[None, :]
    ok = (t > EPS) & valid[None, :]
    x = Pts[:, 0:1] + t * S[0]
    y = Pts[:, 1:2] + t * S[1]
    sgn = np.zeros((n, k))
    for i in range(4):
        A, B = Q[:, i, :], Q[:, (i + 1) % 4, :]
        c = (B[None, :, 0] - A[None, :, 0]) * (y - A[None, :, 1]) - (B[None, :, 1] - A[None, :, 1]) * (x - A[None, :, 0])
        active = np.abs(c) >= 1e-12
        g = np.where(c > 0, 1.0, -1.0)
        ok &= ~(active & (sgn != 0) & (g != sgn))
        sgn = np.where(active & (sgn == 0), g, sgn)
    return ok.any(axis=1)


def shaded_hits(sc, mi, S, obsList, nbr):
    """Boolean per sample point of module mi: is it in shadow for this sun, given blockers (obstacles, neighbour modules)."""
    m = sc["mods"][mi]
    Pts = m.get("_pa")
    if Pts is None:
        Pts = m["_pa"] = np.array(m["pts"], dtype=float)
    hit = np.zeros(Pts.shape[0], dtype=bool)
    for o in obsList:
        hit |= hits_prism_pts(Pts, S, o)
    if len(nbr) and not hit.all():
        N, Q = _module_arrays(sc)
        idx = np.asarray(nbr, dtype=int)
        hit |= hits_modules_any(Pts, S, N[idx], Q[idx])
    return hit


def shaded_fraction(sc, mi, S, obsList, nbr):
    """Shaded fraction of module mi for a sun, given blockers: obstacle list and neighbour module indices."""
    h = shaded_hits(sc, mi, S, obsList, nbr)
    return float(h.sum()) / h.shape[0]


def electrical_loss(m, hit):
    """Output lost to the bypass diodes: a sub-string with a quarter or more of its points shaded is bypassed (a third of
    the module); less than that is lost in proportion, four times over. Conservative; PVsyst's module-string result
    usually lies between this and the plain shaded fraction."""
    band = m["_band"]
    lost = 0.0
    for b in range(3):
        sel = band == b
        n = int(sel.sum())
        if n:
            lost += min(1.0, 4.0 * float(hit[sel].sum()) / n) / 3.0
    return lost


def sun_step(sc, alt, az, elec=None):
    """Whole scene for one sun: shaded fraction per module. If a list is given, the bypass-diode loss per module is stored in it."""
    S = sun_vec(alt, az)
    mods = sc["mods"]
    out = [0.0] * len(mods)
    R = (sc["zmax"] - sc["zmin"]) / math.tan(max(alt, 1) * RAD)
    R2 = R * R
    for mi, m in enumerate(mods):
        nbr = []
        for j, o in enumerate(mods):
            if j == mi:
                continue
            dx = o["c"][0] - m["c"][0]
            dy = o["c"][1] - m["c"][1]
            if dx * dx + dy * dy > R2:
                continue
            if dx * S[0] + dy * S[1] < 0:
                continue                      # blocker must lie toward the sun
            nbr.append(j)
        hit = shaded_hits(sc, mi, S, sc["obs"], nbr)
        out[mi] = float(hit.sum()) / hit.shape[0]
        if elec is not None:
            elec[mi] = electrical_loss(m, hit)
    return out


def incidence(sc, mi, alt, az):
    return max(0, _dot(sc["mods"][mi]["n"], sun_vec(alt, az)))


# ---- hourly analysis over the Klein days ----
def month_step(sc, lat, mIdx, hours):
    day = KLEIN[mIdx][1]
    nd = SE.day_of_year(mIdx, day)
    rows = []
    for h in hours:
        sun = SE.sun_pos(lat, nd, h)
        if sun["alt"] < 3:
            continue                          # below 3 degrees: no beam counted
        el = [0.0] * len(sc["mods"])
        fr = sun_step(sc, sun["alt"], sun["az"], el)
        I = dni(sun["alt"])
        perTab = [{"wsum": 0.0, "lsum": 0.0, "esum": 0.0, "mods": 0, "fr": 0.0} for _ in sc["tabs"]]
        for mi, m in enumerate(sc["mods"]):
            inc = incidence(sc, mi, sun["alt"], sun["az"])
            w = I * inc
            t = perTab[m["tab"]]
            t["wsum"] += w
            t["lsum"] += w * fr[mi]
            t["esum"] += w * el[mi]
            t["mods"] += 1
            t["fr"] += fr[mi]
        rows.append({"h": h, "alt": sun["alt"], "az": sun["az"], "dni": I, "perTab": perTab})
    return {"m": mIdx + 1, "day": day, "rows": rows}


def summarise(sc, months):
    tabs = [{"name": t["name"], "part": t["part"], "level": t["level"], "modules": t["modules"], "w": 0.0, "l": 0.0,
             "e": 0.0, "mon": [{"w": 0.0, "l": 0.0} for _ in months], "hourFrac": 0, "worst": None} for t in sc["tabs"]]
    for mi, mo in enumerate(months):
        dm = MDAYS[mo["m"] - 1]
        for r in mo["rows"]:
            for ti, p in enumerate(r["perTab"]):
                t = tabs[ti]
                t["w"] += p["wsum"] * dm
                t["l"] += p["lsum"] * dm
                t["e"] += p["esum"] * dm
                t["mon"][mi]["w"] += p["wsum"] * dm
                t["mon"][mi]["l"] += p["lsum"] * dm
                f = p["fr"] / p["mods"] if p["mods"] else 0
                if not t["worst"] or f > t["worst"]["frac"]:
                    t["worst"] = {"frac": f, "month": mo["m"], "h": r["h"]}
    tw = tl = te = 0.0
    lev = {}
    for t in tabs:
        t["lossPct"] = 100 * t["l"] / t["w"] if t["w"] > 0 else 0
        t["electricalLossPct"] = 100 * t["e"] / t["w"] if t["w"] > 0 else 0
        te += t["e"]
        t["monthLossPct"] = [100 * x["l"] / x["w"] if x["w"] > 0 else 0 for x in t["mon"]]
        tw += t["w"]
        tl += t["l"]
        k = js_str(t["level"])
        if k not in lev:
            lev[k] = {"level": t["level"], "w": 0.0, "l": 0.0, "modules": 0}
        lev[k]["w"] += t["w"]
        lev[k]["l"] += t["l"]
        lev[k]["modules"] += t["modules"]
    levels = sorted(({"level": x["level"], "modules": x["modules"], "lossPct": 100 * x["l"] / x["w"] if x["w"] > 0 else 0}
                     for x in lev.values()), key=lambda a: a["level"])
    # heat map: share of modules touched, per month and hour (all modules, plain average)
    grid = []
    for mo in months:
        row = []
        for r in mo["rows"]:
            m = sum(p["mods"] for p in r["perTab"])
            f = sum(p["fr"] for p in r["perTab"])
            row.append({"h": r["h"], "frac": f / m if m else 0})
        grid.append(row)
    return {"tables": tabs, "levels": levels, "totalLossPct": 100 * tl / tw if tw > 0 else 0,
            "electricalLossPct": 100 * te / tw if tw > 0 else 0, "grid": grid, "months": months}


def diffuse_loss(sc):
    """Share of the isotropic sky light that the obstacles and the other rows block, as seen by each module: 24 sky
    patches (3 heights x 8 directions), each weighted by its solid angle and by how squarely it faces the module."""
    num = den = 0.0
    for alt in (15, 40, 70):
        for k in range(8):
            az = k * 45 + 22.5
            fr = sun_step(sc, alt, az)
            ca = math.cos(alt * RAD)
            for mi in range(len(sc["mods"])):
                w = incidence(sc, mi, alt, az) * ca
                num += w * fr[mi]
                den += w
    return 100 * num / den if den > 0 else 0.0


def analyse(res, inp, opts=None):
    opts = opts or {}
    if not res or res.get("state") != "ok":
        return {"state": "missing", "missing": ["A valid survey result"]}
    lat = inp.get("lat")
    if not (isinstance(lat, (int, float)) and -60 <= lat <= 70):
        return {"state": "missing", "missing": ["Site latitude (live location)"]}
    sc = scene(res, opts)
    if not sc["mods"]:
        return {"state": "missing", "missing": ["At least one elevated table"]}
    step = opts.get("step") or 1
    hours = []
    h = 5
    while h <= 19:
        hours.append(h)
        h += step
    months = [month_step(sc, lat, i, hours) for i in range(12)]
    sm = summarise(sc, months)
    sm["state"] = "ok"
    sm["modules"] = len(sc["mods"])
    sm["lat"] = lat
    fd = opts.get("diffuseFraction", 0.25)
    sm["diffuseLossPct"] = diffuse_loss(sc)
    sm["diffuseFraction"] = fd
    sm["totalWithDiffusePct"] = (1 - fd) * sm["totalLossPct"] + fd * sm["diffuseLossPct"]
    sm["electricalWithDiffusePct"] = (1 - fd) * sm["electricalLossPct"] + fd * sm["diffuseLossPct"]
    sm["settings"] = {"gridPerModule": opts.get("n") or 4, "stepHours": step, "samples": len(sc["mods"])}
    return sm


def factor_table(res, inp, opts=None):
    """Shading-factor table over a sun-position grid (whole array): PVsyst orientation (azimuth 0 = south, east negative)."""
    opts = opts or {}
    sc = scene(res, opts)
    az0 = opts.get("azFrom", -180)
    az1 = opts.get("azTo", 180)
    da = opts.get("azStep") or 10
    dh = opts.get("hStep") or 5
    azs = []
    a = az0
    while a <= az1 + 1e-9:
        azs.append(a)
        a += da
    hts = []
    h = 0
    while h <= 90 + 1e-9:
        hts.append(h)
        h += dh
    rows = []
    for a in azs:
        row = []
        for h in hts:
            if h < 1:
                row.append(1)                 # sun at the horizon: no beam
                continue
            comp = (a + 180 + 360) % 360
            fr = sun_step(sc, h, comp)
            w = l = 0.0
            for mi in range(len(sc["mods"])):
                wi = incidence(sc, mi, h, comp)
                w += wi
                l += wi * fr[mi]
            row.append(1 - l / w if w > 0 else 1)
        rows.append(row)
    return {"az": azs, "h": hts, "factor": rows}


def csv_hourly(sm):
    L = ["month,day_of_month,solar_hour,sun_height_deg,sun_azimuth_pvsyst_deg(0=south,east negative),table,part_level_m,modules,shaded_fraction"]
    for mo in sm["months"]:
        for r in mo["rows"]:
            for ti, p in enumerate(r["perTab"]):
                t = sm["tables"][ti]
                L.append(",".join([js_str(mo["m"]), js_str(mo["day"]), js_str(r["h"]), to_fixed(r["alt"], 2),
                                   to_fixed(r["az"] - 180, 2), '"' + t["name"].replace('"', "") + '"', js_str(t["level"]),
                                   js_str(p["mods"]), to_fixed(p["fr"] / p["mods"] if p["mods"] else 0, 4)]))
    return "\n".join(L) + "\n"


def csv_factor(ft, lat):
    L = ["# SolarFrame near-shading factor table (beam), whole array. 1 = no shading, 0 = fully shaded. Computed by ray casting on a 4x4 point grid per module.",
         "# Rows: sun azimuth (PVsyst convention: 0 = south, east negative, west positive). Columns: sun height in degrees. Latitude " + js_str(lat) + ".",
         '# Check the layout against the PVsyst "Near shadings > Shading factor table" format before importing; headers are written for reading, not as a PVsyst file.',
         "azimuth\\height," + ",".join(js_str(x) for x in ft["h"])]
    for i, a in enumerate(ft["az"]):
        L.append(js_str(a) + "," + ",".join(to_fixed(x, 4) for x in ft["factor"][i]))
    return "\n".join(L) + "\n"


def dae_scene(res, name=None):
    """COLLADA 1.4.1 scene (metres, Z up, X east, Y north) so PVsyst's Near shadings > Import a 3D scene can do
    its own shading calculation."""
    import re
    sc = scene(res, {"n": 1})
    G = []
    N = []

    def esc(t):
        return re.sub(r"[^A-Za-z0-9_ .\-]", "", str(t)).strip() or "item"

    def geom(i, label, pts, tris):
        G.append('<geometry id="%s-g" name="%s"><mesh><source id="%s-p"><float_array id="%s-pa" count="%d">%s</float_array>'
                 '<technique_common><accessor source="#%s-pa" count="%d" stride="3"><param name="X" type="float"/>'
                 '<param name="Y" type="float"/><param name="Z" type="float"/></accessor></technique_common></source>'
                 '<vertices id="%s-v"><input semantic="POSITION" source="#%s-p"/></vertices><triangles count="%d">'
                 '<input semantic="VERTEX" source="#%s-v" offset="0"/><p>%s</p></triangles></mesh></geometry>'
                 % (i, label, i, i, len(pts) * 3, " ".join("%s %s %s" % (to_fixed(q[0], 4), to_fixed(q[1], 4), to_fixed(q[2], 4)) for q in pts),
                    i, len(pts), i, i, len(tris), i, " ".join(" ".join(str(v) for v in t) for t in tris)))
        N.append('<node id="%s" name="%s"><instance_geometry url="#%s-g"/></node>' % (i, label, i))

    for i, m in enumerate(sc["mods"]):
        tabn = sc["tabs"][m["tab"]]["name"] if m["tab"] < len(sc["tabs"]) else ""
        geom("mod%d" % i, "Module %d (%s)" % (i + 1, esc(tabn)), m["P"], [[0, 1, 2], [0, 2, 3], [0, 2, 1], [0, 3, 2]])
    for i, o in enumerate(sc["obs"]):
        q = o["poly"]
        k = len(q)
        pts = [[a[0], a[1], o["base"]] for a in q] + [[a[0], a[1], o["top"]] for a in q]
        t = []
        for j in range(k):
            a, b = j, (j + 1) % k
            t += [[a, b, b + k], [a, b + k, a + k], [a, b + k, b], [a, a + k, b + k]]       # walls, both faces
        for j in range(1, k - 1):
            t += [[k, k + j, k + j + 1], [k, k + j + 1, k + j], [0, j, j + 1], [0, j + 1, j]]   # top and bottom, both faces
        geom("obs%d" % i, esc(o.get("name") or "Obstacle"), pts, t)
    return ('<?xml version="1.0" encoding="UTF-8"?>\n<COLLADA xmlns="http://www.collada.org/2005/11/COLLADASchema" version="1.4.1">'
            '<asset><contributor><authoring_tool>SolarFrame</authoring_tool></contributor><unit name="meter" meter="1"/>'
            '<up_axis>Z_UP</up_axis></asset><library_geometries>' + "".join(G) + '</library_geometries><library_visual_scenes>'
            '<visual_scene id="scene" name="' + esc(name or "SolarFrame") + '">' + "".join(N) + '</visual_scene></library_visual_scenes>'
            '<scene><instance_visual_scene url="#scene"/></scene></COLLADA>\n')
