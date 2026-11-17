"""EPC Survey floor-sheet geometry (port of the engine part of epc-sheet.js)."""
import math

from .jsnum import js_round


def r2(x):
    return js_round(x * 100) / 100


def dist(a, b):
    return math.hypot(a[0] - b[0], a[1] - b[1])


def set_scale(p1, p2, real):
    """Pixels per metre from two taps on the sheet and the real distance between them (m)."""
    d = dist(p1, p2)
    if not (d >= 4) or not (real is not None and real > 0):
        return float("nan")
    return d / real


def to_m(pt, ppm, H):
    """Sheet pixel (y down) -> metres (y up), origin at the lower-left of the sheet image."""
    return [r2(pt[0] / ppm), r2((H - pt[1]) / ppm)]


def to_px(m, ppm, H):
    return [m[0] * ppm, H - m[1] * ppm]


def rect(a, b, ppm, H):
    p = to_m(a, ppm, H)
    q = to_m(b, ppm, H)
    w = r2(abs(p[0] - q[0]))
    d = r2(abs(p[1] - q[1]))
    if not (w >= 0.1 and d >= 0.1):
        return None
    return {"x": min(p[0], q[0]), "y": min(p[1], q[1]), "w": w, "d": d}


def circle(c, e, ppm, H):
    r = dist(c, e) / ppm
    m = to_m(c, ppm, H)
    if not (r >= 0.05):
        return None
    return {"x": r2(m[0] - r), "y": r2(m[1] - r), "w": r2(2 * r)}
