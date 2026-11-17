"""Site-map geometry (port of the exported EPCMapGeo functions in epc-map.js)."""
import math

TS = 256
SQFT = 10.7639104167097
A_WGS = 6378137.0
E2 = 0.00669437999014


def radii(lat_deg):
    """Meridional M and prime-vertical N radii of curvature on WGS84."""
    s = math.sin(lat_deg * math.pi / 180)
    w = 1 - E2 * s * s
    return {"M": A_WGS * (1 - E2) / w ** 1.5, "N": A_WGS / math.sqrt(w)}


def to_local(pts, lat0, lon0):
    """pts [[lat, lon]] -> metres east/north of (lat0, lon0)."""
    r = radii(lat0)
    k = math.pi / 180
    c = math.cos(lat0 * k)
    return [[(p[1] - lon0) * k * r["N"] * c, (p[0] - lat0) * k * r["M"]] for p in pts]


def _seg_x(a, b, c, d):
    def o(p, q, r):
        return (q[0] - p[0]) * (r[1] - p[1]) - (q[1] - p[1]) * (r[0] - p[0])
    d1, d2, d3, d4 = o(c, d, a), o(c, d, b), o(a, b, c), o(a, b, d)
    return ((d1 > 0 and d2 < 0) or (d1 < 0 and d2 > 0)) and ((d3 > 0 and d4 < 0) or (d3 < 0 and d4 > 0))


def _is_simple(q):
    n = len(q)
    for i in range(n):
        for j in range(i + 1, n):
            if j == i + 1 or (i == 0 and j == n - 1):
                continue
            if _seg_x(q[i], q[(i + 1) % n], q[j], q[(j + 1) % n]):
                return False
    return True


def poly_stats(pts):
    n = len(pts)
    if n < 3:
        return None
    lat0 = sum(p[0] for p in pts) / n
    lon0 = sum(p[1] for p in pts) / n
    q = to_local(pts, lat0, lon0)
    a = cx = cy = per = best = bear = 0.0
    for i in range(n):
        j = (i + 1) % n
        cr = q[i][0] * q[j][1] - q[j][0] * q[i][1]
        a += cr
        cx += (q[i][0] + q[j][0]) * cr
        cy += (q[i][1] + q[j][1]) * cr
        dx = q[j][0] - q[i][0]
        dy = q[j][1] - q[i][1]
        ln = math.sqrt(dx * dx + dy * dy)
        per += ln
        if ln > best:
            best = ln
            bear = (math.atan2(dx, dy) * 180 / math.pi + 360) % 360
    area = abs(a) / 2
    if area < 1e-9:
        return {"area": 0, "perimeter": per, "centroid": [lat0, lon0], "longest": best, "bearing": bear, "simple": False}
    cx /= (3 * a)
    cy /= (3 * a)
    r = radii(lat0)
    k = math.pi / 180
    c = math.cos(lat0 * k)
    return {"area": area, "perimeter": per, "centroid": [lat0 + cy / r["M"] / k, lon0 + cx / (r["N"] * c) / k],
            "longest": best, "bearing": bear, "simple": _is_simple(q)}


def wx(lon, z):
    return (lon + 180) / 360 * TS * 2 ** z


def wy(lat, z):
    s = math.sin(lat * math.pi / 180)
    return (0.5 - math.log((1 + s) / (1 - s)) / (4 * math.pi)) * TS * 2 ** z


def lon_of(x, z):
    return x / (TS * 2 ** z) * 360 - 180


def lat_of(y, z):
    n = math.pi - 2 * math.pi * y / (TS * 2 ** z)
    return 180 / math.pi * math.atan(0.5 * (math.exp(n) - math.exp(-n)))
