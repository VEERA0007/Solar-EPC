"""EPC panel placement engine (port of the engine section of epc-place.js).

Fits module rows inside the areas drawn on the Site map. Geometry only: the roof survey governs,
and wind, structure and shading still need their own checks.
"""
import math

from . import mapgeo

RAD = math.pi / 180
EPS = 1e-9


def in_poly(p, poly):
    c = False
    n = len(poly)
    j = n - 1
    for i in range(n):
        a, b = poly[i], poly[j]
        if (a[1] > p[1]) != (b[1] > p[1]) and p[0] < (b[0] - a[0]) * (p[1] - a[1]) / (b[1] - a[1]) + a[0]:
            c = not c
        j = i
    return c


def _dist_point_rect(px, py, r):
    dx = max(r["s0"] - px, 0, px - r["s1"])
    dy = max(r["t0"] - py, 0, py - r["t1"])
    return math.sqrt(dx * dx + dy * dy)


def _dist_point_seg(px, py, a, b):
    vx, vy = b[0] - a[0], b[1] - a[1]
    l2 = vx * vx + vy * vy
    t = ((px - a[0]) * vx + (py - a[1]) * vy) / l2 if l2 > 0 else 0
    t = max(0, min(1, t))
    dx = px - (a[0] + t * vx)
    dy = py - (a[1] + t * vy)
    return math.sqrt(dx * dx + dy * dy)


def _crosses_interior(a, b, r):
    """Liang-Barsky against the rectangle shrunk by 1e-7."""
    e = 1e-7
    x0, x1, y0, y1 = r["s0"] + e, r["s1"] - e, r["t0"] + e, r["t1"] - e
    if x0 >= x1 or y0 >= y1:
        return False
    dx, dy = b[0] - a[0], b[1] - a[1]
    t0, t1 = 0.0, 1.0
    p = [-dx, dx, -dy, dy]
    q = [a[0] - x0, x1 - a[0], a[1] - y0, y1 - a[1]]
    for i in range(4):
        if abs(p[i]) < 1e-15:
            if q[i] < 0:
                return False
        else:
            t = q[i] / p[i]
            if p[i] < 0:
                if t > t1:
                    return False
                if t > t0:
                    t0 = t
            else:
                if t < t0:
                    return False
                if t < t1:
                    t1 = t
    return t0 <= t1


def dist_seg_rect(a, b, r):
    if _crosses_interior(a, b, r):
        return 0.0
    d = min(_dist_point_rect(a[0], a[1], r), _dist_point_rect(b[0], b[1], r))
    return min(d, _dist_point_seg(r["s0"], r["t0"], a, b), _dist_point_seg(r["s1"], r["t0"], a, b),
               _dist_point_seg(r["s1"], r["t1"], a, b), _dist_point_seg(r["s0"], r["t1"], a, b))


def _too_close(a, b, r, c):
    """An edge through the cell is always a violation, even at zero setback or clearance."""
    return _crosses_interior(a, b, r) or dist_seg_rect(a, b, r) < c - EPS


def valid_cell(r, poly, obs, setback, clear, shade=None):
    cx = (r["s0"] + r["s1"]) / 2
    cy = (r["t0"] + r["t1"]) / 2
    if not in_poly([cx, cy], poly):
        return False
    n = len(poly)
    for i in range(n):
        if _too_close(poly[i], poly[(i + 1) % n], r, setback):
            return False
    for o in obs:
        m = len(o)
        if in_poly([cx, cy], o):
            return False
        for i in range(m):
            if _too_close(o[i], o[(i + 1) % m], r, clear):
                return False
    if shade:                                   # shadow zones: no overlap, touching allowed, no clearance added
        for sp in shade:
            q = len(sp)
            if in_poly([cx, cy], sp):
                return False
            for i in range(q):
                if _too_close(sp[i], sp[(i + 1) % q], r, 0):
                    return False
    return True


def fit(poly, obs, o):
    """poly/obs in the (s,t) frame (metres). o = {w,d,gap,pitch,setback,clear,shade?}.
    Tries several grid offsets, keeps the best."""
    smin = tmin = 1e18
    smax = tmax = -1e18
    for p in poly:
        smin = min(smin, p[0])
        smax = max(smax, p[0])
        tmin = min(tmin, p[1])
        tmax = max(tmax, p[1])
    stepS = o["w"] + o["gap"]
    stepT = o["pitch"]
    cells = ((smax - smin) / stepS) * ((tmax - tmin) / stepT)
    K = 2 if cells > 60000 else (3 if cells > 15000 else 5)
    best = None
    shade = o.get("shade")
    for oi in range(K):
        for oj in range(K):
            s0 = smin + o["setback"] + oi * stepS / K
            t0 = tmin + o["setback"] + oj * stepT / K
            mods = []
            t = t0
            while t + o["d"] <= tmax + EPS:
                s = s0
                while s + o["w"] <= smax + EPS:
                    r = {"s0": s, "s1": s + o["w"], "t0": t, "t1": t + o["d"]}
                    if valid_cell(r, poly, obs, o["setback"], o["clear"], shade):
                        mods.append([s, t])
                    s += stepS
                t += stepT
            if best is None or len(mods) > len(best):
                best = mods
    return best or []


def frame_of(lat0, lon0, gamma):
    """Geographic <-> local frame (rows along u = (cos g, -sin g) east/north, down-slope v = (sin g, cos g))."""
    R = mapgeo.radii(lat0)
    k = math.pi / 180
    c = math.cos(lat0 * k)
    g = gamma * RAD
    cg, sg = math.cos(g), math.sin(g)

    def to(p):
        e = (p[1] - lon0) * k * R["N"] * c
        n = (p[0] - lat0) * k * R["M"]
        return [e * cg - n * sg, e * sg + n * cg]

    def back(s, t):
        e = s * cg + t * sg
        n = -s * sg + t * cg
        return [lat0 + n / R["M"] / k, lon0 + e / (R["N"] * c) / k]

    return {"to": to, "back": back}
