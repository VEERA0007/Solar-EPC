"""EPC guided design engine (port of the EPCAuto part of epc-auto.js).

Everything it fills is an ESTIMATE until the engineer confirms it: the wind speed comes from a
short city table, the roof outline from OpenStreetMap, the coefficients are defaults to be confirmed.
"""
import math

from .jsnum import js_round, parse_float, js_str

# IS 875 (Part 3) Appendix A city values as remembered, NOT machine-verified.
# Rule: the highest value among listed cities within 150 km is used (conservative); none near -> 50.
CITIES = [["Hyderabad", 17.385, 78.4867, 44], ["Warangal", 17.9689, 79.5941, 44], ["Karimnagar", 18.4386, 79.1288, 44],
          ["Nizamabad", 18.6725, 78.0941, 44], ["Khammam", 17.2473, 80.1514, 44],
          ["Visakhapatnam", 17.6868, 83.2185, 50], ["Vijayawada", 16.5062, 80.648, 50], ["Guntur", 16.3067, 80.4365, 50],
          ["Nellore", 14.4426, 79.9865, 50], ["Tirupati", 13.6288, 79.4192, 50], ["Kakinada", 16.9891, 82.2475, 50],
          ["Kurnool", 15.8281, 78.0373, 39], ["Anantapur", 14.6819, 77.6006, 33], ["Bengaluru", 12.9716, 77.5946, 33],
          ["Mysuru", 12.2958, 76.6394, 33], ["Mangaluru", 12.9141, 74.856, 39], ["Hubballi", 15.3647, 75.124, 33],
          ["Chennai", 13.0827, 80.2707, 50], ["Coimbatore", 11.0168, 76.9558, 39], ["Madurai", 9.9252, 78.1198, 39],
          ["Tiruchirappalli", 10.7905, 78.7047, 47], ["Kochi", 9.9312, 76.2673, 39],
          ["Thiruvananthapuram", 8.5241, 76.9366, 39],
          ["Mumbai", 19.076, 72.8777, 44], ["Pune", 18.5204, 73.8567, 39], ["Nagpur", 21.1458, 79.0882, 44],
          ["Nashik", 19.9975, 73.7898, 39], ["Aurangabad", 19.8762, 75.3433, 39],
          ["Ahmedabad", 23.0225, 72.5714, 39], ["Surat", 21.1702, 72.8311, 44], ["Vadodara", 22.3072, 73.1812, 44],
          ["Rajkot", 22.3039, 70.8022, 39],
          ["Delhi", 28.6139, 77.209, 47], ["Jaipur", 26.9124, 75.7873, 47], ["Lucknow", 26.8467, 80.9462, 47],
          ["Kanpur", 26.4499, 80.3319, 47], ["Patna", 25.5941, 85.1376, 47], ["Chandigarh", 30.7333, 76.7794, 47],
          ["Amritsar", 31.634, 74.8723, 47],
          ["Kolkata", 22.5726, 88.3639, 50], ["Bhubaneswar", 20.2961, 85.8245, 50], ["Raipur", 21.2514, 81.6296, 39],
          ["Bhopal", 23.2599, 77.4126, 39], ["Indore", 22.7196, 75.8577, 39], ["Ranchi", 23.3441, 85.3096, 39]]


def hav(a, b, c, d):
    k = math.pi / 180
    x = math.sin((c - a) * k / 2)
    y = math.sin((d - b) * k / 2)
    h = x * x + math.cos(a * k) * math.cos(c * k) * y * y
    return 12742 * math.asin(math.sqrt(h))


def wind_speed(lat, lon):
    near = sorted(({"city": c[0], "vb": c[3], "km": hav(lat, lon, c[1], c[2])} for c in CITIES), key=lambda c: c["km"])
    near = [c for c in near if c["km"] <= 150]
    if not near:
        return {"vb": 50, "city": "none within 150 km", "km": None,
                "note": "No listed city nearby: 50 m/s used as a conservative value."}
    vb = 0
    hi = None
    for c in near:
        if c["vb"] > vb:
            vb = c["vb"]
            hi = c
    return {"vb": vb, "city": near[0]["city"], "km": js_round(near[0]["km"]), "used": hi["city"],
            "note": "Highest of %d listed cities within 150 km (%s, %s m/s). Confirm against IS 875 (Part 3) Appendix A "
                    "and the wind map." % (len(near), hi["city"], hi["vb"])}


# k2, IS 875-3 Table 2 (heights 10, 20, 30, 50 m; linear in between; below 10 m the 10 m value; above 50 m out of scope)
KH = [10, 20, 30, 50]
K2 = {1: [1.05, 1.10, 1.13, 1.17], 2: [1.00, 1.05, 1.08, 1.12], 3: [0.91, 0.97, 1.01, 1.06], 4: [0.80, 0.80, 0.97, 1.02]}


def k2(h, cat):
    try:
        r = K2.get(int(cat))
    except (TypeError, ValueError):
        r = None
    if r is None or not (h is not None and h > 0) or h > 50:
        return float("nan")
    if h <= 10:
        return r[0]
    for i in range(1, 4):
        if h <= KH[i]:
            return r[i - 1] + (r[i] - r[i - 1]) * (h - KH[i - 1]) / (KH[i] - KH[i - 1])
    return float("nan")


# anchor bolts, IS 800:2007 cl. 10.3: Tnb = 0.9 fub An/gmb, Vnsb = fub An/(sqrt3 gmb); gmb = 1.25
AN = {"M12": 84.3, "M16": 157, "M20": 245, "M24": 353}
FUB = {"4.6": 400, "8.8": 800}


def bolt(d, grade):
    an = AN.get(d)
    fu = FUB.get(grade)
    if not an or not fu:
        return None
    return {"d": d, "grade": grade, "tcap": 0.9 * fu * an / 1.25 / 1000, "vcap": fu * an / math.sqrt(3) / 1.25 / 1000}


# section ladder, light to heavy (mm). RHS b x h x t; CHS D x t.
LAD = {"pur": [[40, 60, 2], [50, 100, 2.5], [60, 100, 3], [80, 120, 3.2], [100, 150, 4], [120, 180, 4.5], [150, 200, 5]],
       "raf": [[50, 100, 2.5], [60, 120, 3], [80, 120, 3.2], [100, 150, 4], [120, 180, 4.5], [150, 200, 5], [150, 250, 6]],
       "col": [[76.1, 3.2], [88.9, 3.2], [114.3, 3.6], [139.7, 4], [168.3, 4.5], [193.7, 5], [219.1, 5.9]],
       "brc": [[48.3, 3.2], [60.3, 3.2], [76.1, 3.2], [88.9, 3.2], [114.3, 3.6], [139.7, 4], [168.3, 4.5]]}
BOLTS = [["M16", 4], ["M20", 4], ["M20", 6], ["M24", 6]]


def tilt_for(lat):
    return max(8, min(22, js_round(lat * 0.75)))


def blocks(kw, wp, rows, low, maxPer=None):
    """Module count and array blocks: rows up the slope, at most maxPer modules along a row."""
    n = math.ceil(kw * 1000 / wp - 1e-9)
    if not n > 0:
        return {"n": 0, "list": []}
    rows = rows or 2
    maxPer = maxPer or 14
    per = math.ceil(n / rows)
    lst = []
    left = n
    i = 0
    if per <= maxPer:
        return {"n": n, "list": [{"name": "Block 1", "rows": rows, "perRow": per, "low": low}], "modules": rows * per}
    while left > 0:
        i += 1
        m = min(left, rows * maxPer)
        p = math.ceil(m / rows)
        lst.append({"name": "Block %d" % i, "rows": rows, "perRow": p, "low": low})
        left -= rows * p
    return {"n": n, "list": lst, "modules": sum(b["rows"] * b["perRow"] for b in lst)}


def _local_scales(lat):
    k = math.pi / 180
    f = lat * k
    mLat = 111132.92 - 559.82 * math.cos(2 * f) + 1.175 * math.cos(4 * f)
    mLon = 111412.84 * math.cos(f) - 93.5 * math.cos(3 * f)
    return mLat, mLon


def footprint(json, lat, lon):
    """OpenStreetMap building footprint (Overpass JSON with geometry) nearest the pin -> polygon area, height."""
    best = None
    els = (json or {}).get("elements") or []
    for w in els:
        geom = w.get("geometry")
        if w.get("type") != "way" or not geom or len(geom) < 4:
            continue
        pts = [[g["lat"], g["lon"]] for g in geom]
        mLat, mLon = _local_scales(lat)
        X = [[(p[1] - lon) * mLon, (p[0] - lat) * mLat] for p in pts]
        a = per = 0.0
        n = len(X)
        for i in range(n - 1):
            a += X[i][0] * X[i + 1][1] - X[i + 1][0] * X[i][1]
            per += math.hypot(X[i + 1][0] - X[i][0], X[i + 1][1] - X[i][1])
        a = abs(a) / 2
        inside = False
        j = n - 2
        for i in range(n - 1):
            if (X[i][1] > 0) != (X[j][1] > 0):
                if 0 < (X[j][0] - X[i][0]) * (0 - X[i][1]) / (X[j][1] - X[i][1]) + X[i][0]:
                    inside = not inside
            j = i
        d = 0.0
        if not inside:
            d = 1e9
            for i in range(n - 1):
                p, q = X[i], X[i + 1]
                dx, dy = q[0] - p[0], q[1] - p[1]
                L = dx * dx + dy * dy
                t = max(0, min(1, -(p[0] * dx + p[1] * dy) / L)) if L else 0
                d = min(d, math.hypot(p[0] + t * dx, p[1] + t * dy))
        tg = w.get("tags") or {}
        h = parse_float(tg.get("height"))
        lv = parse_float(tg.get("building:levels"))
        ht = h if math.isfinite(h) else (lv * 3.2 if math.isfinite(lv) else float("nan"))
        if best is None or d < best["dist"] or (d == best["dist"] and a > best["area"]):
            best = {"area": a, "perimeter": per, "dist": d, "inside": inside, "height": ht, "id": w.get("id"),
                    "tags": tg, "poly": pts[:-1]}
    return best


def inset(poly, d):
    """Inward offset of a simple polygon (points [lat,lon], not closed) by d metres, mitred corners.
    Returns {poly, area (m2)} or None when the shape collapses, crosses itself, or the area does not shrink."""
    n = len(poly)
    if n < 3 or not d > 0:
        return None
    lat0, lon0 = poly[0][0], poly[0][1]
    mLat, mLon = _local_scales(lat0)
    X = [[(p[1] - lon0) * mLon, (p[0] - lat0) * mLat] for p in poly]

    def area(P):
        a = 0.0
        for i in range(len(P)):
            j = (i + 1) % len(P)
            a += P[i][0] * P[j][1] - P[j][0] * P[i][1]
        return a / 2

    A0 = area(X)
    sg = 1 if A0 > 0 else -1
    if abs(A0) < 1:
        return None
    L = []
    for i in range(n):
        p, q = X[i], X[(i + 1) % n]
        dx, dy = q[0] - p[0], q[1] - p[1]
        l = math.hypot(dx, dy)
        if l < 1e-9:
            return None
        dx /= l
        dy /= l
        nx, ny = -dy * sg, dx * sg
        L.append([p[0] + nx * d, p[1] + ny * d, dx, dy])
    Y = []
    for i in range(n):
        a, b = L[(i + n - 1) % n], L[i]
        den = a[2] * b[3] - a[3] * b[2]
        if abs(den) < 1e-9:
            return None
        t = ((b[0] - a[0]) * b[3] - (b[1] - a[1]) * b[2]) / den
        Y.append([a[0] + a[2] * t, a[1] + a[3] * t])
    for i in range(n):
        e0 = [X[(i + 1) % n][0] - X[i][0], X[(i + 1) % n][1] - X[i][1]]
        e1 = [Y[(i + 1) % n][0] - Y[i][0], Y[(i + 1) % n][1] - Y[i][1]]
        if e0[0] * e1[0] + e0[1] * e1[1] <= 0:
            return None                                   # an edge flipped: collapsed

    def o(p, q, r):
        return (q[0] - p[0]) * (r[1] - p[1]) - (q[1] - p[1]) * (r[0] - p[0])

    def cross(a, b, c, e):
        return o(a, b, c) * o(a, b, e) < 0 and o(c, e, a) * o(c, e, b) < 0

    for i in range(n):
        for j in range(i + 2, n):
            if i == 0 and j == n - 1:
                continue
            if cross(Y[i], Y[(i + 1) % n], Y[j], Y[(j + 1) % n]):
                return None
    A1 = abs(area(Y))
    if not (A1 > 0 and A1 < abs(A0)):
        return None
    return {"poly": [[lat0 + p[1] / mLat, lon0 + p[0] / mLon] for p in Y], "area": A1}


def usable_sqft(area, per, setback):
    """Usable roof: footprint less a setback strip along the perimeter (A - P d), floored at 0. Returns sq ft."""
    u = max(0, area - per * setback)
    return u * 10.7639104167
