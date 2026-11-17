"""EPC Wind & Structure engine: IS 875 (Part 3) wind pressure and IS 800 (LSM) member and anchor checks.

Port of the engine section of epc-wind.js. PRELIMINARY: every code coefficient is entered by
the user (nothing is looked up), results are never approved here.
"""
import math

from . import thin

E_STEEL = 200000.0
GM0 = 1.10


def _rr(B, H, Rc):
    As = Rc * Rc * (1 - math.pi / 4)
    Ics = Rc ** 4 * (1 / 3 - math.pi / 16)
    yo = H / 2 - Rc
    Isp = yo * yo * As + 2 * yo * (Rc ** 3 / 6) + Ics
    return B * H - 4 * As, B * H ** 3 / 12 - 4 * Isp


def rhs_props(b, h, t):
    """Rectangular hollow section (mm), rounded corners Ro=2t, Ri=t; load along h."""
    if not (b > 0 and h > 0 and t > 0) or 2 * t >= min(b, h):
        return None

    def integ(B, H):
        oA, oI = _rr(B, H, 2 * t)
        iA, iI = _rr(B - 2 * t, H - 2 * t, t)
        return oA - iA, oI - iI

    xA, xI = integ(b, h)
    _, yI = integ(h, b)
    return {"A": xA, "Ix": xI, "Iy": yI, "Zx": xI / (h / 2), "Zy": yI / (b / 2), "Av": xA * h / (b + h)}


def chs_props(D, t):
    """Circular hollow section, mm units."""
    if not (D > 0 and t > 0) or 2 * t >= D:
        return None
    d = D - 2 * t
    A = math.pi / 4 * (D * D - d * d)
    I = math.pi / 64 * (D ** 4 - d ** 4)
    return {"A": A, "Ix": I, "Iy": I, "Zx": I / (D / 2), "Zy": I / (D / 2), "Av": 2 * A / math.pi,
            "chs": True, "D": D, "t": t}


def wind_pressure(p):
    """p: Vb, k1..k4, Kd, Ka, Kc. Returns Vz (m/s), pz and pd (N/m2)."""
    Vz = p["Vb"] * p["k1"] * p["k2"] * p["k3"] * p["k4"]
    pz = 0.6 * Vz * Vz
    pd = p["Kd"] * p["Ka"] * p["Kc"] * pz
    return {"Vz": Vz, "pz": pz, "pd": pd}


def member_check(sec, fy, L, s, loads, limit, biaxial=False):
    """Member under a UDL of unit-area pressures. L in m, s (tributary width) in m.
    sec: {b,h,t,circ}. loads: {ult:[{name,n,s}], ser:[{name,n}]}. Returns utilisation by combo."""
    circ = bool(sec.get("circ"))
    pr = chs_props(sec["b"], sec["t"]) if circ else rhs_props(sec["b"], sec["h"], sec["t"])
    if not pr:
        return {"error": "Section dimensions are not valid (wall thickness must be less than half the smaller side)."}
    eps = math.sqrt(250 / fy)
    if circ:
        slender = sec["b"] / sec["t"] > 146 * eps * eps
    else:
        slender = max((sec["b"] - 3 * sec["t"]) / sec["t"], (sec["h"] - 3 * sec["t"]) / sec["t"]) > 42 * eps
    Mdx = pr["Zx"] * fy / GM0 / 1e6
    Mdy = pr["Zy"] * fy / GM0 / 1e6
    Vd = pr["Av"] * fy / (math.sqrt(3) * GM0) / 1e3     # kNm, kNm, kN
    reduced = False
    if not circ:                                          # thin-wall box: effective-width properties
        tx = thin.rect(sec["b"], sec["h"], sec["t"], fy)
        ty = thin.rect(sec["h"], sec["b"], sec["t"], fy)
        if tx and ty:
            reduced = tx["reduced"] or ty["reduced"]
            slender = tx["tooThin"] or tx["shearBuckling"] or ty["tooThin"]
            Mdx = min(pr["Zx"], tx["W"]) * fy / GM0 / 1e6
            Mdy = min(pr["Zy"], ty["W"]) * fy / GM0 / 1e6
    combos = []
    g = None
    gu = 0.0
    gs = -1.0
    for c in loads["ult"]:
        w = c["n"] * s                                    # kN/m
        ws = c["s"] * s if biaxial else 0
        Mx = abs(w) * L * L / 8
        My = abs(ws) * L * L / 8
        V = abs(w) * L / 2
        u = Mx / Mdx + (My / Mdy if biaxial else 0)
        us = V / Vd
        combos.append({"name": c["name"], "w": w, "Mx": Mx, "My": My, "V": V, "util": u, "shearUtil": us})
        if u > gu:
            gu = u
            g = combos[-1]
        if us > gs:
            gs = us
    dmax = 0.0
    dname = ""
    for c in loads["ser"]:
        w = abs(c["n"] * s)
        d = 5 * w * (L * 1000) ** 4 / (384 * E_STEEL * pr["Ix"])
        if d > dmax:
            dmax = d
            dname = c["name"]
    dlim = L * 1000 / limit
    return {"props": pr, "eps": eps, "slender": slender, "reduced": reduced, "Mdx": Mdx, "Mdy": Mdy, "Vd": Vd,
            "combos": combos, "gov": g, "maxUtil": gu, "maxShear": gs,
            "defl": dmax, "deflCombo": dname, "deflLimit": dlim, "deflUtil": dmax / dlim,
            "ok": (not slender) and gu <= 1 and gs <= 1 and dmax <= dlim}


def load_sets(q, beta, wd, wu):
    """q: {dead, live} kN/m2 on slope area; wd, wu kN/m2 normal pressures; beta in radians."""
    c = math.cos(beta)
    sn = math.sin(beta)
    g = q["dead"]
    l = q["live"]
    ult = [
        {"name": "1.5(DL+LL)", "n": 1.5 * (g + l) * c, "s": 1.5 * (g + l) * sn},
        {"name": "1.5DL+1.5WL(down)", "n": 1.5 * g * c + 1.5 * wd, "s": 1.5 * g * sn},
        {"name": "1.2(DL+LL+WL down)", "n": 1.2 * (g * c + l * c + wd), "s": 1.2 * (g + l) * sn},
        {"name": "0.9DL+1.5WL(uplift)", "n": 0.9 * g * c - 1.5 * wu, "s": 0.9 * g * sn},
    ]
    ser = [{"name": "DL+LL", "n": (g + l) * c}, {"name": "DL+WL(down)", "n": g * c + wd},
           {"name": "DL+WL(uplift)", "n": g * c - wu}]
    return {"ult": ult, "ser": ser}


def anchors(q, beta, wu, fs, Lr, nb, Tcap, Vcap):
    """Per column: slope area carried = fs * Lr/2."""
    Ac = fs * Lr / 2
    c = math.cos(beta)
    sn = math.sin(beta)
    D = q["dead"] * Ac                                    # kN dead per column (vertical)
    T = 1.5 * wu * c * Ac - 0.9 * D                       # factored net uplift per column
    H = 1.5 * wu * sn * Ac                                # horizontal at base for the uplift case
    out = {"Ac": Ac, "dead": D, "uplift": T, "horiz": H, "compression": 1.5 * (q["dead"] + q["live"]) * Ac}
    if T > 0:
        t = T / nb
        v = H / nb
        out.update({"perBoltT": t, "perBoltV": v, "util": (t / Tcap) ** 2 + (v / Vcap) ** 2,
                    "tUtil": t / Tcap, "vUtil": v / Vcap, "needsAnchor": True})
    else:
        v2 = H / nb
        out.update({"needsAnchor": False, "perBoltV": v2, "vUtil": v2 / Vcap, "util": (v2 / Vcap) ** 2})
    out["foundationWeightMin"] = max(0.0, 1.5 * wu * c * Ac / 0.9 - D)   # 0.9(D+Wf) >= 1.5 Wu,v
    return out
