"""Solar EPC backend: serves the web app and exposes every Python engine over HTTP.

    python -m solar_epc.server [--host 127.0.0.1] [--port 8765] [--assets DIR]

POST /api/call           {"engine": "EPCFem", "fn": "solve", "args": [...]}  ->  {"result": ...}
GET  /api/constants/<e>  constants of an engine (tables, section ladders, ...)
GET  /api/health         liveness probe
GET  /                   the web app (static assets), so UI and API share one origin

The engine names and function names are the ones the JavaScript engines exported (EPCFem.solve, ...), so the
existing screens keep working through the thin stubs in epc-remote.js. Numbers that JSON cannot carry (NaN, +-Infinity)
travel as the strings "__NaN__", "__Infinity__", "__-Infinity__" in both directions.
"""
import argparse
import math
import os
import traceback
from pathlib import Path

import numpy as np
from flask import Flask, Response, jsonify, request, send_from_directory

from . import analysis, auto, bom, fem, livewind, place, sheet, shading, shadow, staad, struct3d, survey, thin, wind

NAN, INF, NINF = "__NaN__", "__Infinity__", "__-Infinity__"


def _add_kg(K, mtype, P, L):
    arr = np.array(K, dtype=float)
    fem.add_kg(arr, mtype, P, L)
    return arr.tolist()


def _gumbel(maxima, T=None):
    g = livewind.gumbel(maxima, T)
    return None if g is None else {"mu": g["mu"], "beta": g["beta"], "T50": g["T50"]}


def _run(r, *keys):
    return {k: r[k] for k in keys if k in r}


# engine name -> {js function name: python callable taking the JS positional arguments}
REGISTRY = {
    "EPCFem": {"solve": fem.solve, "combine": fem.combine, "stations": fem.stations, "rhs": fem.rhs, "chs": fem.chs,
               "axes": fem.axes, "addKg": _add_kg, "solveSecond": fem.solve_second},
    "EPCThin": {"rect": thin.rect, "rho": thin.rho, "ks": thin.ks, "lam": thin.lam},
    "EPCAnalysisEngine": {"geometry": analysis.geometry, "build": analysis.build, "analyse": analysis.analyse,
                          "fcd": analysis.fcd, "section": analysis.section, "pieceRows": analysis.piece_rows},
    "EPCWindEngine": {"rhsProps": wind.rhs_props, "chsProps": wind.chs_props, "windPressure": wind.wind_pressure,
                      "memberCheck": wind.member_check, "loadSets": wind.load_sets, "anchors": wind.anchors},
    "EPCShadowEngine": {"declination": shadow.declination, "sunPos": shadow.sun_pos, "rowPitch": shadow.row_pitch,
                        "obstacleReach": shadow.obstacle_reach, "dayOfYear": shadow.day_of_year,
                        "criticalDay": shadow.critical_day},
    "EPCAuto": {"windSpeed": auto.wind_speed, "k2": auto.k2, "bolt": auto.bolt, "tiltFor": auto.tilt_for,
                "blocks": auto.blocks, "footprint": auto.footprint, "inset": auto.inset, "usableSqft": auto.usable_sqft},
    "EPCLiveWind": {"analyse": livewind.analyse, "gumbel": _gumbel, "sectors": livewind.sectors,
                    "compare": livewind.compare},
    "EPCPlaceEngine": {"fit": place.fit, "inPoly": place.in_poly, "distSegRect": place.dist_seg_rect,
                       "validCell": place.valid_cell},
    "EPCSheet": {"setScale": sheet.set_scale, "toM": sheet.to_m, "toPx": sheet.to_px, "rect": sheet.rect,
                 "circle": sheet.circle},
    "EPCStaad": {"build": staad.build},
    "EPCStruct3D": {"members": struct3d.members},
    "EPCSurvey": {"calc": survey.calc, "layoutBlocks": survey.layout_blocks, "planShade": survey.plan_shade,
                  "convexOverlap": survey.convex_overlap, "groupTables": survey.group_tables,
                  "shadowHull": survey.shadow_hull, "hull": survey.hull, "blocksLevel": survey.blocks_level,
                  "stampText": survey.stamp_text, "project": survey.project, "isoModel": survey.iso_model,
                  "sheetToEN": survey.sheet_to_en, "enToSheet": survey.en_to_sheet, "enToST": survey.en_to_st,
                  "stToEN": survey.st_to_en, "obstaclePoly": survey.obstacle_poly},
    # the JS signatures also took the Survey / Shadow engine objects; the stub drops them before the call
    "EPCShading": {"scene": shading.scene, "makeModule": shading.make_module, "sunVec": shading.sun_vec,
                   "dni": shading.dni, "hitsPrism": shading.hits_prism, "hitsModule": shading.hits_module,
                   "shadedFraction": shading.shaded_fraction, "sunStep": shading.sun_step, "analyse": shading.analyse,
                   "factorTable": shading.factor_table, "csvHourly": shading.csv_hourly, "csvFactor": shading.csv_factor,
                   "daeScene": shading.dae_scene},
    "EPCBom": {"secText": bom.sec_text, "kgPerMm": bom.kg_per_mm, "kgPerM": bom.kg_per_m, "plateKg": bom.plate_kg,
               "kwpText": bom.kwp_text, "titleText": bom.title_text, "structure": bom.structure,
               "walkway": bom.walkway, "build": bom.build, "csvOf": bom.csv_of},
}

CONSTANTS = {
    "EPCFem": {"E": fem.E_STEEL, "G": fem.G_STEEL, "GAMMA": fem.GAMMA_STEEL},
    "EPCAnalysisEngine": {"ULS": analysis.ULS, "SLS": analysis.SLS},
    "EPCAuto": {"CITIES": auto.CITIES, "LAD": auto.LAD, "BOLTS": auto.BOLTS},
    "EPCSurvey": {"MAXBLOCKS": survey.MAXBLOCKS},
    "EPCStruct3D": {"RHO": struct3d.RHO, "NAME": struct3d.NAME},
    "EPCSurvey": {"MAXBLOCKS": survey.MAXBLOCKS},
    "EPCShading": {"KLEIN": shading.KLEIN, "MDAYS": shading.MDAYS},
}


# ---------- JSON with NaN / Infinity carried as strings ----------
def encode(o):
    if isinstance(o, dict):
        return {str(k): encode(v) for k, v in o.items() if not (isinstance(k, str) and k.startswith("_"))}
    if isinstance(o, (list, tuple)):
        return [encode(v) for v in o]
    if isinstance(o, np.ndarray):
        return encode(o.tolist())
    if isinstance(o, np.generic):
        return encode(o.item())
    if isinstance(o, float):
        if math.isnan(o):
            return NAN
        if math.isinf(o):
            return INF if o > 0 else NINF
        return o
    return o


def decode(o):
    if isinstance(o, dict):
        return {k: decode(v) for k, v in o.items()}
    if isinstance(o, list):
        return [decode(v) for v in o]
    if o == NAN:
        return float("nan")
    if o == INF:
        return float("inf")
    if o == NINF:
        return float("-inf")
    return o


def create_app(assets=None):
    import json
    app = Flask(__name__, static_folder=None)
    root = Path(assets or os.environ.get("EPC_ASSETS") or
                Path(__file__).resolve().parent.parent / "gensolar-android-project/gensolar-android/app/src/main/assets")

    def reply(obj, status=200):
        return Response(json.dumps(encode(obj), allow_nan=False, separators=(",", ":")), status=status,
                        mimetype="application/json")

    @app.after_request
    def cors(r):                      # the app may be opened from file:// or a wrapper origin
        r.headers["Access-Control-Allow-Origin"] = "*"
        r.headers["Access-Control-Allow-Headers"] = "content-type"
        r.headers["Access-Control-Allow-Methods"] = "GET, POST, OPTIONS"
        return r

    @app.route("/api/health")
    def health():
        return reply({"ok": True, "engines": sorted(REGISTRY)})

    @app.route("/api/constants/<engine>")
    def constants(engine):
        if engine not in REGISTRY:
            return reply({"error": "unknown engine " + engine}, 404)
        return reply(CONSTANTS.get(engine, {}))

    @app.route("/api/call", methods=["POST", "OPTIONS"])
    def call():
        if request.method == "OPTIONS":
            return Response(status=204)
        try:
            body = decode(json.loads(request.get_data(as_text=True)))
            fn = REGISTRY[body["engine"]][body["fn"]]
        except KeyError as e:
            return reply({"error": "unknown engine or function: %s" % e}, 404)
        except ValueError as e:
            return reply({"error": "bad request: %s" % e}, 400)
        try:
            return reply({"result": fn(*(body.get("args") or []))})
        except Exception as e:        # noqa: BLE001  engine errors reach the page as a JS exception
            return reply({"error": "%s: %s" % (type(e).__name__, e), "trace": traceback.format_exc(limit=4)}, 500)

    @app.route("/", defaults={"path": "index.html"})
    @app.route("/<path:path>")
    def static_files(path):
        if not root.is_dir():
            return Response("assets folder not found: %s" % root, 404)
        return send_from_directory(root, path)

    return app


def main():
    ap = argparse.ArgumentParser(description="Solar EPC backend and web app")
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=8765)
    ap.add_argument("--assets", default=None, help="folder with index.html and the epc-*.js screens")
    a = ap.parse_args()
    create_app(a.assets).run(host=a.host, port=a.port, threaded=True)


if __name__ == "__main__":
    main()
