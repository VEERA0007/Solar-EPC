"""EPC Analysis engine: builds the 3D frame model of one Layout block, runs the IS 800 load
combinations through the FEM solver and checks every member.

Port of epc-analysis.js. PRELIMINARY: first-order linear analysis (plus P-delta check), never
approved here. Units: kN, m, MPa for steel strengths. Global axes: X across the frames (along
the purlins), Y up the slope (horizontal), Z up.
"""
import math

from . import fem as F
from . import thin as T

GM0 = 1.10
E_MPA = 2e5
RAD = math.pi / 180
ALPHA = {"a": 0.21, "b": 0.34, "c": 0.49, "d": 0.76}


def _round(x):
    """JavaScript Math.round (halves round up)."""
    return math.floor(x + 0.5)


def num(v, d):
    try:
        x = float(v)
    except (TypeError, ValueError):
        return d
    return x if math.isfinite(x) else d


# ---------- Layout geometry (mm), same rules as the Layout tab ----------
def geometry(S, bi):
    blocks = S["blocks"]
    if bi >= len(blocks):
        return None
    b = blocks[bi]
    m = S["module"]
    t = num(S.get("tilt"), 5) * RAD
    ct = math.cos(t)
    st = math.sin(t)
    portrait = m["orient"] == "portrait"
    dS = m["len"] if portrait else m["wid"]
    dP = m["wid"] if portrait else m["len"]
    gap = S["gap"]
    rows = max(1, _round(b["rows"]))
    per = max(1, _round(b["perRow"]))
    rafterLen = rows * dS + (rows - 1) * gap + 2 * S["rafterOvh"]
    runLen = per * dP + (per - 1) * gap
    fs = max(500, S["frameSpacing"])
    nRaf = max(2, math.ceil((runLen - 2 * S["purlinOvh"]) / fs - 1e-9) + 1)
    purlinLen = max(runLen, (nRaf - 1) * fs + 2 * S["purlinOvh"])
    sSl = max(500, S["colSpacingH"]) / ct
    inner = max(0, rafterLen - 2 * S["colInset"])
    nCol = max(2, math.ceil(inner / sSl - 1e-9) + 1)
    span = inner / (nCol - 1)
    spanZ = span * st
    heights = [b["low"] + i * spanZ for i in range(nCol)]
    return {"b": b, "t": t, "ct": ct, "st": st, "dS": dS, "dP": dP, "gap": gap, "rows": rows, "per": per,
            "rafterLen": rafterLen, "runLen": runLen, "nRaf": nRaf, "purlinLen": purlinLen, "fs": fs,
            "nCol": nCol, "span": span, "spanH": span * ct, "spanZ": spanZ, "heights": heights,
            "x0": (purlinLen - (nRaf - 1) * fs) / 2, "colInset": S["colInset"], "rafterOvh": S["rafterOvh"]}


def section(typ, b, h, t):
    """mm in, m out."""
    if typ == "CHS":
        return F.chs(b / 1000, t / 1000)
    if h is None or b is None or t is None:
        return None
    return F.rhs(b / 1000, h / 1000, t / 1000)


# ---------- model ----------
def build(c, P):
    pts = {}
    plist = []
    mem = []
    mm = 1 / 1000

    def pt(x, y, z):
        k = (_round(x * 1e6), _round(y * 1e6), _round(z * 1e6))
        if k not in pts:
            pts[k] = {"x": x, "y": y, "z": z}
            plist.append(pts[k])
        return pts[k]

    def add(a, b, typ, sec, roll, kind, seg, label, extra=None):
        o = {"a": a, "b": b, "type": typ, "sec": sec, "roll": roll, "kind": kind, "seg": seg, "label": label}
        if extra:
            o.update(extra)
        mem.append(o)

    tn = c["st"]                                   # dz/ds along the slope
    low = c["b"]["low"]

    def zr(s):
        return (low + (s - c["colInset"]) * tn) * mm

    def yr(s):
        return s * c["ct"] * mm

    nCol = c["nCol"]
    colS = [c["colInset"] + i * c["span"] for i in range(nCol)]
    purS = []
    for r in range(c["rows"]):
        base = c["rafterOvh"] + r * (c["dS"] + c["gap"])
        purS.append(base + c["dS"] * 0.2)
        purS.append(base + c["dS"] * 0.8)
    xs = [(c["x0"] + j * c["fs"]) * mm for j in range(c["nRaf"])]
    X0 = 0
    X1 = c["purlinLen"] * mm
    for j in range(c["nRaf"]):
        x = xs[j]
        sl = sorted([0, c["rafterLen"]] + colS + purS)
        u = []
        for s in sl:
            if not u or s - u[-1] > 0.5:
                u.append(s)
        for i in range(len(u) - 1):
            mid = (u[i] + u[i + 1]) / 2
            k = sum(1 for cs in colS if cs < mid)
            lab = "R%d.%d" % (j + 1, k + 1)
            add(pt(x, yr(u[i]), zr(u[i])), pt(x, yr(u[i + 1]), zr(u[i + 1])), "beam", P["raf"], 0, "rafter", lab, lab,
                {"cant": "B" if k == 0 else ("A" if k == nCol else None), "piece": "R%d" % (j + 1), "pidx": j})
        for i in range(nCol):
            ytop = yr(colS[i])
            ztop = zr(colS[i])
            zl = [0, ztop, P["tieFrac"] * ztop]
            if i == nCol - 1:
                zl.append(P["brcFrac"] * ztop)
            zl.sort()
            zu = []
            for z in zl:
                if not zu or z - zu[-1] > 1e-6:
                    zu.append(z)
            for q in range(len(zu) - 1):
                lab = "C%d.%d" % (j + 1, i + 1)
                add(pt(x, ytop, zu[q]), pt(x, ytop, zu[q + 1]), "beam", P["col"], 90, "column", lab, lab,
                    {"piece": lab, "pidx": i})
        ytk = yr(colS[nCol - 1])
        zt = zr(colS[nCol - 1])
        yb = yr(colS[nCol - 2])
        lab = "B%d" % (j + 1)
        add(pt(x, yb, 0), pt(x, ytk, P["brcFrac"] * zt), "truss", P["brc"], 0, "brace", lab, lab,
            {"piece": lab, "pidx": j})
    for i in range(nCol):
        yy = yr(colS[i])
        zz = P["tieFrac"] * zr(colS[i])
        for j in range(c["nRaf"] - 1):
            lab = "T%d.%d" % (i + 1, j + 1)
            add(pt(xs[j], yy, zz), pt(xs[j + 1], yy, zz), "truss", P["tie"], 0, "tie", lab, lab,
                {"piece": "T%d" % (i + 1), "pidx": i})
    for p, s in enumerate(purS):
        y = yr(s)
        z = zr(s)
        xl = [X0] + xs + [X1]
        for q in range(len(xl) - 1):
            lab = "P%d.%d" % (p + 1, q + 1)
            add(pt(xl[q], y, z), pt(xl[q + 1], y, z), "beam", P["pur"], c["t"] / RAD, "purlin", lab, lab,
                {"cant": "B" if q == 0 else ("A" if q == len(xl) - 2 else None), "piece": "P%d" % (p + 1), "pidx": p})
    plist.sort(key=lambda p: (p["x"], p["y"], p["z"]))
    for i, p in enumerate(plist):
        p["i"] = i
    nodes = [[p["x"], p["y"], p["z"]] for p in plist]
    members = [{"a": m["a"]["i"], "b": m["b"]["i"], "type": m["type"], "sec": m["sec"], "roll": m["roll"]} for m in mem]
    supports = {}
    bases = []
    for p in plist:
        if abs(p["z"]) < 1e-9:
            supports[p["i"]] = [1, 1, 1, 1, 1, 1] if P["fixed"] else [1, 1, 1, 0, 0, 0]
            bases.append(p["i"])
    # loads (global kN/m on the purlins)
    n = [0, -math.sin(c["t"]), math.cos(c["t"])]
    s = P["s"]
    cases = {"DL": {"udl": {}}, "LL": {"udl": {}}, "WLd": {"udl": {}}, "WLu": {"udl": {}}, "WLx": {"udl": {}}}
    for mi, m in enumerate(mem):
        if m["kind"] != "purlin":
            continue
        cases["DL"]["udl"][mi] = [0, 0, -P["dead"] * s]
        cases["LL"]["udl"][mi] = [0, 0, -P["live"] * s]
        cases["WLd"]["udl"][mi] = [-n[0] * P["wd"] * s, -n[1] * P["wd"] * s, -n[2] * P["wd"] * s]
        cases["WLu"]["udl"][mi] = [n[0] * P["wu"] * s, n[1] * P["wu"] * s, n[2] * P["wu"] * s]
        cases["WLx"]["udl"][mi] = [P["wx"] * s, 0, 0]       # wind along the rows: horizontal, parallel to the purlins
    return {"model": {"nodes": nodes, "members": members, "supports": supports, "cases": cases},
            "mem": mem, "bases": bases, "xs": xs}


# ---------- design capacities (IS 800 LSM) ----------
def fcd(fy, klr, alpha):
    fcc = math.pi * math.pi * E_MPA / (klr * klr)
    lam = math.sqrt(fy / fcc)
    phi = 0.5 * (1 + alpha * (lam - 0.2) + lam * lam)
    return min(fy / GM0, fy / GM0 / (phi + math.sqrt(max(0, phi * phi - lam * lam))))


def _thin_caps(sec, fy):
    """Thin-wall box sections: effective-width properties; capacities and flags (sec in m, fy in MPa)."""
    if sec["type"] == "CHS":
        eps = math.sqrt(250 / fy)
        return {"reduced": False, "slender": sec["b"] / sec["t"] > 146 * eps * eps, "Ac": sec["A"],
                "Wy": sec["Zy"], "Wz": sec["Zz"]}
    tx = T.rect(sec["b"] * 1000, sec["h"] * 1000, sec["t"] * 1000, fy)
    ty = T.rect(sec["h"] * 1000, sec["b"] * 1000, sec["t"] * 1000, fy)
    if not tx or not ty:
        e2 = math.sqrt(250 / fy)
        return {"reduced": False,
                "slender": max((sec["b"] - 3 * sec["t"]) / sec["t"], (sec["h"] - 3 * sec["t"]) / sec["t"]) > 42 * e2,
                "Ac": sec["A"], "Wy": sec["Zy"], "Wz": sec["Zz"]}
    return {"reduced": tx["reduced"] or ty["reduced"],
            "slender": tx["tooThin"] or tx["shearBuckling"] or ty["tooThin"],
            "Ac": min(sec["A"], tx["Ac"] * 1e-6), "Wy": min(sec["Zy"], tx["W"] * 1e-9),
            "Wz": min(sec["Zz"], ty["W"] * 1e-9)}


def slender_sec(sec, fy):
    return _thin_caps(sec, fy)["slender"]


def ncd(sec, th, fy, klr, alpha):
    """Compression resistance with effective area: lambda = sqrt(Aeff fy / Ncr)."""
    ar = th["Ac"] / sec["A"]
    lam = klr / (math.pi * math.sqrt(E_MPA / fy)) * math.sqrt(ar)
    phi = 0.5 * (1 + alpha * (lam - 0.2) + lam * lam)
    chi = min(1, 1 / (phi + math.sqrt(max(0, phi * phi - lam * lam))))
    return chi * th["Ac"] * fy * 1000 / GM0


ULS = [{"name": "1.5(DL+LL)", "f": {"DL": 1.5, "LL": 1.5}},
       {"name": "1.5DL+1.5WL(down)", "f": {"DL": 1.5, "WLd": 1.5}},
       {"name": "1.2(DL+LL+WL down)", "f": {"DL": 1.2, "LL": 1.2, "WLd": 1.2}},
       {"name": "0.9DL+1.5WL(uplift)", "f": {"DL": 0.9, "WLu": 1.5}},
       {"name": "1.2(DL+LL+WL along +X)", "f": {"DL": 1.2, "LL": 1.2, "WLx": 1.2}},
       {"name": "1.2(DL+LL+WL along -X)", "f": {"DL": 1.2, "LL": 1.2, "WLx": -1.2}},
       {"name": "0.9DL+1.5WL(along +X)", "f": {"DL": 0.9, "WLx": 1.5}},
       {"name": "0.9DL+1.5WL(along -X)", "f": {"DL": 0.9, "WLx": -1.5}}]
SLS = [{"name": "DL+LL", "f": {"DL": 1, "LL": 1}}, {"name": "DL+WL(down)", "f": {"DL": 1, "WLd": 1}},
       {"name": "DL+WL(uplift)", "f": {"DL": 1, "WLu": 1}}, {"name": "DL+WL(along +X)", "f": {"DL": 1, "WLx": 1}},
       {"name": "DL+WL(along -X)", "f": {"DL": 1, "WLx": -1}}]


def _dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def analyse(S, bi, W, I):
    """I = {fy?, K, bclass, lim?, swayLim, nb?, tcap?, vcap?, nst, base, tieFrac, brcFrac, col*/brc* section fields}.
    W carries the Wind & Structure tab values (v, L, s, q, wd, wu, wx). Returns the full result."""
    c = geometry(S, bi)
    if not c:
        return {"error": "Block not found"}
    v = W["v"]
    fy = v["fy"]
    alpha = ALPHA.get(I.get("bclass"), 0.34)
    warn = []
    if abs(num(S.get("tilt"), 0) - W["L"]["tilt"]) > 0.01:
        return {"error": "Layout tilt (%s°) differs from the Site tilt (%s°). Make them equal first."
                         % (_js(S.get("tilt")), _js(W["L"]["tilt"]))}
    if v["nPur"] != 2:
        return {"error": 'The Layout draws 2 purlins per module row. Set "Purlins per module row" = 2 on Wind & '
                         'Structure (now %s).' % _js(v["nPur"])}
    sec = {"pur": section(v["pType"], v.get("pb"), v.get("ph"), v.get("pt")), "raf": section(v["rType"], v.get("rb"), v.get("rh"), v.get("rt")),
           "col": section(I["colType"], I.get("colB"), I.get("colH"), I.get("colT")),
           "brc": section(I["brcType"], I.get("brcB"), I.get("brcH"), I.get("brcT"))}
    sec["tie"] = sec["brc"]
    for k in sec:
        if not sec[k]:
            return {"error": "A section is not valid (wall thickness must be less than half the smaller side): " + k}
    P = {"pur": sec["pur"], "raf": sec["raf"], "col": sec["col"], "brc": sec["brc"], "tie": sec["tie"],
         "fixed": I.get("base") == "Fixed", "tieFrac": I["tieFrac"], "brcFrac": I["brcFrac"],
         "s": W["s"], "dead": W["q"]["dead"], "live": W["q"]["live"], "wd": W["wd"], "wu": W["wu"], "wx": W.get("wx") or 0}
    B = build(c, P)
    try:
        res = F.solve(B["model"])
    except Exception as e:                                    # noqa: BLE001
        return {"error": "Model error: " + str(e)}
    if res.get("error"):
        return {"error": res["error"]}
    mem = B["mem"]
    nst = I.get("nst") or 8
    # physical pieces as a fabricator cuts them
    pcs = {}
    porder = []
    for mi, m in enumerate(mem):
        k = m["kind"] + ":" + m["piece"]
        p = pcs.get(k)
        if p is None:
            p = pcs[k] = {"key": m["piece"], "kind": m["kind"], "idx": m["pidx"], "len": 0, "sec": m["sec"]}
            porder.append(k)
        p["len"] += res["mem"][mi]["L"] * 1000
    pieces = [pcs[k] for k in porder]
    cres = {cb["name"]: F.combine(res, cb["f"]) for cb in ULS + SLS}
    # second order (P-delta) for the ultimate combinations
    cres2 = {}
    p2 = {"amp": 1, "iters": 0, "errors": [], "combos": {}}
    for cb in ULS:
        s2 = F.solve_second(B["model"], cb["f"], {"first": cres[cb["name"]], "memL": res["mem"]})
        if s2.get("error"):
            p2["errors"].append(cb["name"] + ": " + s2["error"])
            continue
        cres2[cb["name"]] = s2["cres"]
        p2["iters"] = max(p2["iters"], s2["iters"])
        u1 = max([0.0] + [math.hypot(d[0], d[1], d[2]) for d in cres[cb["name"]]["disp"]])
        u2 = max([0.0] + [math.hypot(d[0], d[1], d[2]) for d in s2["cres"]["disp"]])
        a = u2 / u1 if u1 > 1e-12 else 1
        p2["combos"][cb["name"]] = a
        p2["amp"] = max(p2["amp"], a)
    # segments
    segs = {}
    order = []
    for mi, m in enumerate(mem):
        sid = m["kind"] + ":" + m["seg"]
        if sid not in segs:
            segs[sid] = {"id": sid, "label": m["label"], "kind": m["kind"], "els": [], "sec": m["sec"],
                         "type": m["type"], "cant": m.get("cant") or None}
            order.append(sid)
        segs[sid]["els"].append(mi)
    lst = [segs[i] for i in order]
    model = B["model"]
    for sg in lst:
        sg["L"] = 0.0
        for mi in sg["els"]:
            sg["L"] += res["mem"][mi]["L"]
        s0 = sg["sec"]
        sg["fy"] = fy
        sg["r"] = min(s0["ry"], s0["rz"])
        sg["KLr"] = I["K"] * sg["L"] / sg["r"]
        th = _thin_caps(s0, fy)
        sg["reduced"] = th["reduced"]
        sg["Ntd"] = s0["A"] * fy * 1000 / GM0
        sg["Mdy"] = th["Wy"] * fy * 1000 / GM0
        sg["Mdz"] = th["Wz"] * fy * 1000 / GM0
        sg["Vd"] = s0["Av"] * fy * 1000 / (math.sqrt(3) * GM0)
        sg["Ncd"] = ncd(s0, th, fy, max(sg["KLr"], 1), alpha)
        sg["slender"] = th["slender"]
        maxN = minN = maxMy = maxMz = maxV = u = 0.0
        uc = ""
        anyComp = False
        for cb0 in ULS:
            for pas, cr in enumerate((cres[cb0["name"]], cres2.get(cb0["name"]))):
                if not cr:
                    continue
                cbname = cb0["name"] + (" (P-Δ)" if pas else "")
                for mi in sg["els"]:
                    for p in F.stations(res, cr, mi, nst, None):
                        N = p["N"]
                        Nd = sg["Ncd"] if N < 0 else sg["Ntd"]
                        if N > maxN:
                            maxN = N
                        if N < minN:
                            minN = N
                        if N < -1e-6:
                            anyComp = True
                        ut = abs(N) / Nd
                        if sg["type"] == "beam":
                            ut += abs(p["My"]) / sg["Mdy"] + abs(p["Mz"]) / sg["Mdz"]
                            maxMy = max(maxMy, abs(p["My"]))
                            maxMz = max(maxMz, abs(p["Mz"]))
                            maxV = max(maxV, math.hypot(p["Vy"], p["Vz"]))
                        if ut > u:
                            u = ut
                            uc = cbname
        sg.update({"maxN": maxN, "minN": minN, "maxMy": maxMy, "maxMz": maxMz, "maxV": maxV, "util": u, "combo": uc})
        sg["shearUtil"] = maxV / sg["Vd"] if sg["type"] == "beam" else 0
        sg["slLimit"] = 180 if anyComp else 400
        sg["slUtil"] = sg["KLr"] / sg["slLimit"]
        sg["axialUtil"] = max(maxN / sg["Ntd"], -minN / sg["Ncd"])
        # deflection (beams that carry area load: purlin and rafter)
        sg["defl"] = 0.0
        sg["deflLimit"] = 0
        sg["deflCombo"] = ""
        if sg["type"] == "beam" and sg["kind"] in ("purlin", "rafter"):
            R = res["mem"][sg["els"][0]]["R"]
            ex, ey, ez = R[0], R[1], R[2]
            nA = model["members"][sg["els"][0]]["a"]
            pA = model["nodes"][nA]
            last = model["members"][sg["els"][-1]]["b"]
            pB = model["nodes"][last]
            Ls = _dot([pB[0] - pA[0], pB[1] - pA[1], pB[2] - pA[2]], ex)
            sg["deflLimit"] = (2 if sg["cant"] else 1) * Ls * 1000 / v["lim"]
            for cb in SLS:
                cr = cres[cb["name"]]

                def loc(n, cr=cr):
                    d = cr["disp"][n]
                    rot = [d[3], d[4], d[5]]
                    return {"y": _dot(ey, d), "z": _dot(ez, d), "ty": _dot(ey, rot), "tz": _dot(ez, rot)}

                dA = loc(nA)
                dB = loc(last)
                sup = dB if sg["cant"] == "B" else (dA if sg["cant"] == "A" else None)
                sx = Ls if sg["cant"] == "B" else 0
                for mi in sg["els"]:
                    m = model["members"][mi]
                    pa = model["nodes"][m["a"]]
                    xa = _dot([pa[0] - pA[0], pa[1] - pA[1], pa[2] - pA[2]], ex)
                    da = loc(m["a"])
                    db = loc(m["b"])
                    Le = res["mem"][mi]["L"]
                    for p in F.stations(res, cr, mi, nst, m["sec"]):
                        t = p["x"] / Le
                        s = xa + p["x"]
                        dy = da["y"] + (db["y"] - da["y"]) * t + p["dv"]
                        dz = da["z"] + (db["z"] - da["z"]) * t + p["dw"]
                        if sup:
                            ds = s - sx
                            ry = sup["y"] + sup["tz"] * ds                # tangent at the support: v' = θz, w' = −θy
                            rz = sup["z"] - sup["ty"] * ds
                        else:
                            ry = dA["y"] + (dB["y"] - dA["y"]) * s / Ls
                            rz = dA["z"] + (dB["z"] - dA["z"]) * s / Ls
                        d = math.hypot(dy - ry, dz - rz) * 1000
                        if d > sg["defl"]:
                            sg["defl"] = d
                            sg["deflCombo"] = cb["name"]
        sg["deflUtil"] = sg["defl"] / sg["deflLimit"] if sg["deflLimit"] else 0
        sg["ok"] = (not sg["slender"]) and sg["util"] <= 1 and sg["shearUtil"] <= 1 and sg["slUtil"] <= 1 and \
            (not sg["deflLimit"] or sg["defl"] <= sg["deflLimit"])
        sg["worst"] = max(sg["util"], sg["shearUtil"], sg["slUtil"], sg["deflUtil"])
    # member utilisation per element, for colouring
    elUtil = [0] * len(mem)
    for sg in lst:
        for mi in sg["els"]:
            elUtil[mi] = sg["worst"]
    # base reactions and anchors
    reacts = []
    nb, tcap, vcap = v["nb"], v["tcap"], v["vcap"]
    for n in B["bases"]:
        row = {"node": n, "p": model["nodes"][n], "combos": {}}
        Tm = Hs = Cm = Hx = Hy = M = 0.0
        for cb in ULS:
            row["combos"][cb["name"]] = cres[cb["name"]]["reactions"][str(n)]
            for cr in (cres[cb["name"]], cres2.get(cb["name"])):
                if not cr:
                    continue
                r = cr["reactions"][str(n)]
                Tm = max(Tm, -r[2])
                Cm = max(Cm, r[2])
                Hs = max(Hs, math.hypot(r[0], r[1]))
                Hx = max(Hx, abs(r[0]))
                Hy = max(Hy, abs(r[1]))
                M = max(M, math.hypot(r[3], r[4]))
        row.update({"uplift": Tm, "comp": Cm, "shear": Hs, "Hx": Hx, "Hy": Hy, "moment": M})
        u = 0.0
        for cb in ULS:
            for cr in (cres[cb["name"]], cres2.get(cb["name"])):
                if not cr:
                    continue
                r = cr["reactions"][str(n)]
                t = max(0, -r[2]) / nb
                s2 = math.hypot(r[0], r[1]) / nb
                u = max(u, (t / tcap) ** 2 + (s2 / vcap) ** 2)
        row["anchorUtil"] = u
        reacts.append(row)
    # sway of column tops
    sway = {"util": 0, "val": 0, "lim": 0, "node": -1, "combo": ""}
    colTops = {}
    for mi, m in enumerate(mem):
        if m["kind"] == "column":
            n = model["members"][mi]["b"]
            z = model["nodes"][n][2]
            if n not in colTops or colTops[n] < z:
                colTops[n] = z
    topSet = set()
    for mi, m in enumerate(mem):
        if m["kind"] == "rafter":
            topSet.add(model["members"][mi]["a"])
            topSet.add(model["members"][mi]["b"])
    for cb in SLS:
        cr = cres[cb["name"]]
        for n in sorted(colTops):
            if n not in topSet:
                continue
            H = model["nodes"][n][2]
            d = math.hypot(cr["disp"][n][0], cr["disp"][n][1])
            ut = d / (H / I["swayLim"])
            if ut > sway["util"]:
                sway = {"util": ut, "val": d * 1000, "lim": H / I["swayLim"] * 1000, "node": n, "combo": cb["name"]}
    umax = 0.0
    uc2 = None
    for cb in ULS + SLS:
        for i, d in enumerate(cres[cb["name"]]["disp"]):
            t = math.hypot(d[0], d[1], d[2])
            if t > umax:
                umax = t
                uc2 = {"combo": cb["name"], "node": i}
    # verdict
    fails = []
    for e in p2["errors"]:
        fails.append("Second-order (P-Δ) analysis, " + e)
    for sg in lst:
        nm = sg["kind"] + " " + sg["label"]
        if sg["slender"]:
            fails.append(nm + ": section is slender (not covered)")
        if sg["util"] > 1:
            fails.append("%s: combined utilisation %.2f > 1 (%s)" % (nm, sg["util"], sg["combo"]))
        if sg["shearUtil"] > 1:
            fails.append("%s: shear utilisation %.2f > 1" % (nm, sg["shearUtil"]))
        if sg["slUtil"] > 1:
            fails.append("%s: slenderness KL/r %.0f > %s" % (nm, sg["KLr"], sg["slLimit"]))
        if sg["deflLimit"] and sg["defl"] > sg["deflLimit"]:
            fails.append("%s: deflection %.1f mm > %.1f mm" % (nm, sg["defl"], sg["deflLimit"]))
    for i, r in enumerate(reacts):
        if r["anchorUtil"] > 1:
            fails.append("Base %d: anchor bolt interaction %.2f > 1" % (i + 1, r["anchorUtil"]))
    if sway["util"] > 1:
        fails.append("Frame sway %.1f mm > %.1f mm" % (sway["val"], sway["lim"]))
    if any(g["reduced"] for g in lst):
        warn.append("Thin-wall box sections: effective-width properties are used for bending and compression "
                    "(Winter method, as in EN 1993-1-5; IS 801 uses the same method with slightly different "
                    "coefficients). Confirm against IS 801 with your engineer.")
    if I.get("base") == "Fixed":
        warn.append("Fixed base: base moments are listed but the anchor check uses forces only. Base plate and "
                    "anchor design for moment is the engineer's.")
    return {"ok": True, "state": "fail" if fails else "pass", "fails": fails, "warn": warn, "c": c, "P": P, "sec": sec,
            "nodes": model["nodes"], "mem": mem, "members": model["members"], "res": res, "cres": cres,
            "cres2": cres2, "p2": p2, "segs": lst, "pieces": pieces, "elUtil": elUtil, "reacts": reacts,
            "sway": sway, "umax": umax, "umaxAt": uc2, "nNodes": len(model["nodes"]), "nMembers": len(mem),
            "ULS": ULS, "SLS": SLS, "I": I, "fy": fy}


def _js(x):
    """Format a number the way JavaScript string concatenation does (5 not 5.0)."""
    if isinstance(x, float) and x == int(x) and abs(x) < 1e21:
        return str(int(x))
    return str(x)


# Group the pieces of an analysed block into fabricator-style rows.
ROLE = {"column": "col", "rafter": "raf", "purlin": "pur", "brace": "brc", "tie": "brc"}
RANK = {"column": 0, "rafter": 1, "purlin": 2, "brace": 3, "tie": 4}


def piece_rows(r):
    """Columns are listed by position from the low edge (COLUMN 1 is the shortest), everything else by
    length. Lengths are whole mm, as cut; qty is the number of identical pieces."""
    rows = []
    by = {}
    for p in r["pieces"]:
        ln = _round(p["len"])
        k = "%s|%s|%d" % (p["kind"], p["idx"] if p["kind"] == "column" else "", ln)
        o = by.get(k)
        if not o:
            o = by[k] = {"kind": p["kind"], "role": ROLE[p["kind"]], "idx": p["idx"] if p["kind"] == "column" else 0,
                         "len": ln, "qty": 0, "sec": p["sec"]}
            rows.append(o)
        o["qty"] += 1
    rows.sort(key=lambda o: (RANK[o["kind"]], o["idx"], o["len"]))
    cnt = {}
    for o in rows:
        cnt[o["kind"]] = cnt.get(o["kind"], 0) + 1
    seen = {}
    nb = 0
    for o in rows:
        seen[o["kind"]] = seen.get(o["kind"], 0) + 1
        if o["kind"] == "column":
            o["part"] = "COLUMN"
            o["desc"] = "COLUMN %d" % (o["idx"] + 1)
        elif o["kind"] == "rafter":
            o["part"] = "RAFTER"
            o["desc"] = "RAFTER %d" % seen["rafter"] if cnt["rafter"] > 1 else "RAFTER"
        elif o["kind"] == "purlin":
            o["part"] = "PURLIN"
            o["desc"] = "PURLIN %d" % seen["purlin"] if cnt["purlin"] > 1 else "PURLIN"
        else:
            o["part"] = "BRACING"
            nb += 1
            o["desc"] = "BRACING %d%s" % (nb, " (DIAGONAL)" if o["kind"] == "brace" else " (COLUMN TIE)")
    return rows
