"""The API as plain functions: handle(method, path, body) -> (status, content_type, text, filename).

Both front doors use it, so they behave identically and are tested once:
  * solarframe.api   (Flask server, for a PC / hosted server)
  * the Android app  (Python running inside the app through Chaquopy, no server needed)
Nothing here imports Flask.
"""
import collections
import json
import threading
import urllib.parse
import uuid

from . import auto, dxf, pipeline, shading, staad, survey

MAX_DESIGNS = 50
_store = collections.OrderedDict()
_lock = threading.Lock()
JSON = "application/json"


def _ok(obj):
    return 200, JSON, json.dumps(pipeline.clean(obj), allow_nan=False), None


def _err(msg, code=400):
    return code, JSON, json.dumps({"error": msg}), None


def _project(body):
    try:
        p = json.loads(body) if body else None
    except ValueError:
        return None
    return p if isinstance(p, dict) else None


def health():
    return _ok({"ok": True, "service": "solarframe", "version": "1.0.0"})


def site(q):
    try:
        lat, lon = float(q["lat"]), float(q["lon"])
    except (KeyError, ValueError):
        return _err("lat and lon are required numbers")
    if not (6 <= lat <= 37.5 and 68 <= lon <= 98):
        return _err("Location must be inside India (lat 6 to 37.5, lon 68 to 98)")
    return _ok({"basicWindSpeed": auto.wind_speed(lat, lon), "suggestedTiltDeg": auto.tilt_for(lat)})


def evaluate(body, q):
    p = _project(body)
    if p is None:
        return _err("Send the project as a JSON object")
    level = int(q["level"]) if str(q.get("level", "")).lstrip("-").isdigit() else None
    try:
        out = pipeline.evaluate(p, fixed_level=level)
    except (KeyError, TypeError, ValueError) as e:
        import traceback
        fr = traceback.extract_tb(e.__traceback__)[-1]
        return _err("Project could not be read: %s (%s line %d)" % (e, fr.filename.replace("\\", "/").split("/")[-1], fr.lineno))
    pub = pipeline.public(out)
    if out.get("_runs"):
        did = uuid.uuid4().hex[:12]
        with _lock:
            _store[did] = {"runs": out["_runs"], "S": out["_S"], "bom": out["bom"], "name": p.get("name") or "Project",
                           "project": p, "res": out["survey"], "sin": pipeline.survey_input(p),
                           "structure": out.get("structure")}
            while len(_store) > MAX_DESIGNS:
                _store.popitem(last=False)
        pub["designId"] = did
    return _ok(pub)


def shade(body):
    p = _project(body)
    if p is None:
        return _err("Send the project as a JSON object")
    miss = pipeline.validate(p)
    if miss:
        return _ok({"state": "missing", "missing": miss})
    sin = pipeline.survey_input(p)
    res = survey.calc(sin)
    if res.get("state") != "ok":
        return _ok({"state": res.get("state"), "missing": res.get("warnings", [])})
    sm = shading.analyse(res, sin, _shade_opts(p))
    if sm.get("state") != "ok":
        return _ok({"state": sm.get("state"), "missing": sm.get("warnings", [])})
    return _ok({
        "state": "ok", "modules": sm["modules"], "totalLossPct": sm["totalLossPct"], "levels": sm["levels"],
        "electricalLossPct": sm["electricalLossPct"], "diffuseLossPct": sm["diffuseLossPct"],
        "diffuseFraction": sm["diffuseFraction"], "totalWithDiffusePct": sm["totalWithDiffusePct"],
        "electricalWithDiffusePct": sm["electricalWithDiffusePct"], "settings": sm["settings"],
        "tables": [{k: t[k] for k in ("name", "part", "level", "modules", "lossPct", "electricalLossPct", "monthLossPct")} for t in sm["tables"]],
        "heatmap": [[c["frac"] for c in row] for row in sm["grid"]],
        "heatmapHours": [c["h"] for c in sm["grid"][0]] if sm["grid"] else []})


def _shade_opts(p):
    """shadingAccuracy 'standard' = 4x4 points per module, hourly; anything else (default) = 6x6 points, every half hour."""
    if str(p.get("shadingAccuracy") or "detailed").lower() == "standard":
        return {}
    return {"n": 6, "step": 0.5}


def _safe(name):
    return "".join(c if c.isalnum() or c in "-_" else "_" for c in str(name))[:40] or "design"


def _design(did):
    with _lock:
        d = _store.get(did)
        if d is not None:
            _store.move_to_end(did)
    return d


def export(did, what, q):
    d = _design(did)
    if d is None:
        return _err("Unknown or expired design; evaluate the project again", 404)
    if what == "bom.csv":
        return 200, "text/csv", d["bom"]["csv"], "%s_BOM.csv" % d["bom"]["title"]
    if what == "staad.std":
        try:
            i = int(q.get("block", 0))
        except ValueError:
            return _err("block must be a number")
        if not (0 <= i < len(d["runs"])):
            return _err("block must be between 0 and %d" % (len(d["runs"]) - 1))
        txt = staad.build(d["runs"][i], "%s %s" % (d["name"], d["S"]["blocks"][i]["name"]))
        return 200, "text/plain", txt, "block%d.std" % (i + 1)
    if what == "plan.dxf":
        txt = dxf.build(d["name"], d["project"], d["res"], d.get("structure"))
        return 200, "application/dxf", txt, "%s_plan.dxf" % _safe(d["name"])
    if what == "scene.dae":
        return 200, "model/vnd.collada+xml", shading.dae_scene(d["res"], d["name"]), "%s_PVsyst_scene.dae" % _safe(d["name"])
    if what == "shading-factors.csv":
        fine = q.get("fine") == "1"
        ft = shading.factor_table(d["res"], d["sin"], {"azStep": 10 if fine else 15, "hStep": 5 if fine else 10})
        return 200, "text/csv", shading.csv_factor(ft, d["sin"]["lat"]), "%s_shading_factors.csv" % _safe(d["name"])
    if what == "shading-hourly.csv":
        sm = shading.analyse(d["res"], d["sin"], _shade_opts(d["project"]))
        if sm.get("state") != "ok":
            return _err("No shading result: %s" % ", ".join(sm.get("missing", [])))
        return 200, "text/csv", shading.csv_hourly(sm), "%s_shading_hourly.csv" % _safe(d["name"])
    return _err("Unknown export", 404)


def handle(method, path, body=""):
    """Route one request. path may carry a query string (?lat=1&lon=2)."""
    u = urllib.parse.urlsplit(path)
    q = {k: v[0] for k, v in urllib.parse.parse_qs(u.query).items()}
    parts = [x for x in u.path.split("/") if x]
    if len(parts) < 2 or parts[0] != "v1":
        return _err("Not found", 404)
    r = parts[1:]
    try:
        if method == "GET" and r == ["health"]:
            return health()
        if method == "GET" and r == ["site"]:
            return site(q)
        if method == "POST" and r == ["evaluate"]:
            return evaluate(body, q)
        if method == "POST" and r == ["shading"]:
            return shade(body)
        if method == "GET" and len(r) == 3 and r[0] == "designs":
            return export(r[1], r[2], q)
    except Exception as e:                       # never let a bug become a crash of the host (server or phone app)
        return _err("Calculation failed: %s" % e, 500)
    return _err("Not found", 404)


def call(method, path, body=""):
    """Entry point for the Android app: everything in, one JSON string out."""
    status, ctype, text, _ = handle(method, path, body)
    return json.dumps({"status": status, "body": text})
