"""EPC shadow analysis: sun position, shadow-free row pitch and obstacle shadow reach.

Port of the engine section of epc-shadow.js. Pure geometry (no irradiance).
Times are local SOLAR time (equation of time and longitude offset are ignored: up to ~16 min).
"""
import math

RAD = math.pi / 180
DEG = 180 / math.pi
MDAYS = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31]


def day_of_year(m, d):
    """m is the zero-based month index (0 = Jan), d the day of month."""
    return d + sum(MDAYS[:m])


def declination(n):
    return 23.45 * math.sin(RAD * 360 * (284 + n) / 365)      # degrees, Cooper


def sun_pos(lat_deg, n, hour):
    """hour = solar time, 12 = noon. Azimuth 0..360 measured from north."""
    d = declination(n) * RAD
    p = lat_deg * RAD
    H = (hour - 12) * 15 * RAD
    sa = math.sin(p) * math.sin(d) + math.cos(p) * math.cos(d) * math.cos(H)
    sa = max(-1.0, min(1.0, sa))
    alt = math.asin(sa)
    ca = math.cos(alt)
    az = 0.0
    if ca > 1e-9:
        c = (math.sin(d) - math.sin(alt) * math.sin(p)) / (ca * math.cos(p))
        c = max(-1.0, min(1.0, c))
        az = math.acos(c) * DEG
        if H > 0:
            az = 360 - az                                       # afternoon: west of south
    return {"alt": alt * DEG, "az": az}


def critical_day(lat):
    """Winter solstice of the hemisphere."""
    return day_of_year(11, 21) if lat >= 0 else day_of_year(5, 21)


def _hours(h1, h2):
    h = h1
    while h <= h2 + 1e-9:
        yield h
        h += 0.25


def row_pitch(lat, n, h1, h2, depth, tilt, azim):
    """Row pitch so the front row never shades the one behind inside [h1,h2] on day n.
    depth = slant length of one row (m); tilt, array azimuth (180 = south) in degrees."""
    b = tilt * RAD
    rise = depth * math.sin(b)
    proj = depth * math.cos(b)
    worst = 0.0
    worst_h = None
    worst_alt = None
    usable = False
    for h in _hours(h1, h2):
        s = sun_pos(lat, n, h)
        if s["alt"] <= 0.5:
            continue
        usable = True
        comp = rise / math.tan(s["alt"] * RAD) * math.cos((s["az"] - azim) * RAD)   # reach toward the row behind
        if comp > worst:
            worst = comp
            worst_h = h
            worst_alt = s["alt"]
    return {"pitch": proj + worst, "shadow": worst, "proj": proj, "rise": rise,
            "hour": worst_h, "alt": worst_alt, "usable": usable}


def obstacle_reach(lat, n, h1, h2, height):
    """Longest shadow of a vertical obstacle."""
    worst = 0.0
    worst_h = None
    for h in _hours(h1, h2):
        s = sun_pos(lat, n, h)
        if s["alt"] <= 0.5:
            continue
        L = height / math.tan(s["alt"] * RAD)
        if L > worst:
            worst = L
            worst_h = h
    return {"reach": worst, "hour": worst_h}
