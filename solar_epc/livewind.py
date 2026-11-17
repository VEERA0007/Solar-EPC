"""EPC live wind check (port of epc-livewind.js).

Past daily wind gusts at the site from the free Open-Meteo archive (ERA5 reanalysis), turned into a
50-year extreme-gust estimate (Gumbel fit to the yearly maxima) and the directions the strongest
winds come from. This is a CROSS-CHECK only: ERA5 is a ~9 km model, so it reads LOWER than a real
3-second gust. The design value stays the IS 875 (Part 3) Vb the engineer confirms.
"""
import datetime
import json
import math
import urllib.request

from .jsnum import js_round, to_fixed

EULER = 0.5772156649
SECT = ["N", "NE", "E", "SE", "S", "SW", "W", "NW"]


def _mean(a):
    return sum(a) / len(a)


def _sd(a):
    m = _mean(a)
    return math.sqrt(sum((x - m) * (x - m) for x in a) / (len(a) - 1))


def gumbel(maxima, T=None):
    """Gumbel (method of moments) return level for period T years."""
    if not maxima or len(maxima) < 8:
        return None
    m = _mean(maxima)
    s = _sd(maxima)
    b = s * math.sqrt(6) / math.pi
    mu = m - EULER * b

    def level(t):
        return mu - b * math.log(-math.log(1 - 1 / t))

    return {"mu": mu, "beta": b, "level": level, "T50": level(T or 50)}


def _finite(x):
    # JavaScript isFinite(null) is true (null -> 0), so missing values count as 0 here
    return True if x is None else math.isfinite(x)


def sectors(speed, dirs, frac=None):
    """Direction (degrees the wind comes FROM) counts for the strongest days."""
    sp = [0.0 if x is None else x for x in speed]
    dr = [0.0 if x is None else x for x in dirs]
    idx = [i for i in range(len(speed)) if i < len(dirs) and _finite(speed[i]) and _finite(dirs[i])]
    if len(idx) < 30:
        return None
    idx.sort(key=lambda i: -sp[i])
    n = max(10, js_round(len(idx) * (frac or 0.05)))
    c = [0] * 8
    for i in range(n):
        d = ((dr[idx[i]] % 360) + 360) % 360
        c[int(math.floor(((d + 22.5) % 360) / 45))] += 1
    ranked = sorted(([SECT[k], v] for k, v in enumerate(c)), key=lambda x: -x[1])
    return {"n": n, "counts": c, "names": SECT, "top": ranked[0][0], "thresh": sp[idx[n - 1]]}


def analyse(d):
    """d = Open-Meteo daily object {time, wind_gusts_10m_max, wind_speed_10m_max, wind_direction_10m_dominant}."""
    if not d or not d.get("time") or not d.get("wind_gusts_10m_max"):
        return {"state": "error", "msg": "The wind service returned no daily gust data."}
    by_y = {}
    cnt = {}
    gusts = d["wind_gusts_10m_max"]
    for i, t in enumerate(d["time"]):
        y = int(str(t)[:4])
        g = gusts[i]
        if g is None or not math.isfinite(g):
            continue
        cnt[y] = cnt.get(y, 0) + 1
        if y not in by_y or g > by_y[y]:
            by_y[y] = g
    years = sorted(y for y in by_y if cnt[y] >= 330)
    mx = [by_y[y] for y in years]
    if len(years) < 8:
        return {"state": "error", "msg": "Fewer than 8 complete years of data came back, so no extreme-value fit is made."}
    G = gumbel(mx, 50)
    allv = [g for g in gusts if g is not None and math.isfinite(g)]
    peak_i = gusts.index(max(allv))
    return {"state": "ok", "years": len(years), "from": years[0], "to": years[-1], "maxObserved": max(mx),
            "maxDate": d["time"][peak_i], "meanAnnualMax": _mean(mx), "gust50": G["T50"], "gust100": G["level"](100),
            "annual": [[y, mx[k]] for k, y in enumerate(years)],
            "dirs": sectors(gusts, d.get("wind_direction_10m_dominant") or [], 0.05)}


def fetch_data(lat, lon, timeout=60):
    """Download 25 years of daily gusts from Open-Meteo and analyse them (server-side, needs internet)."""
    y1 = datetime.date.today().year - 1
    y0 = y1 - 24
    u = ("https://archive-api.open-meteo.com/v1/archive?latitude=%.4f&longitude=%.4f&start_date=%d-01-01&end_date=%d-12-31"
         "&daily=wind_gusts_10m_max,wind_speed_10m_max,wind_direction_10m_dominant&wind_speed_unit=ms&timezone=auto"
         % (lat, lon, y0, y1))
    with urllib.request.urlopen(u, timeout=timeout) as r:
        j = json.load(r)
    if j and j.get("error"):
        raise RuntimeError(j.get("reason") or "service error")
    return analyse(j.get("daily"))


def compare(a, vbCode):
    """Wording next to the code value: never replaces it."""
    if not a or a.get("state") != "ok":
        return ""
    r = a["gust50"]
    if not (vbCode and vbCode > 0):
        return "No code value to compare with."
    if r > vbCode:
        return ("WARNING: the reanalysis 50-year gust (%s m/s) is ABOVE the basic wind speed in use (%s m/s), although "
                "reanalysis normally reads low. Do not proceed until the IS 875-3 value for this site is confirmed."
                % (to_fixed(r, 1), _num(vbCode)))
    return ("The reanalysis 50-year gust (%s m/s) is below the basic wind speed in use (%s m/s). That is expected: the "
            "model smooths local gusts, so this does not confirm the code value." % (to_fixed(r, 1), _num(vbCode)))


def _num(x):
    return str(int(x)) if float(x) == int(x) else str(x)
