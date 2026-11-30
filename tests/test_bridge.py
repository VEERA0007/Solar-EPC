"""The framework-free entry point the Android app calls (Chaquopy), exercised exactly as the app does: JSON strings in and out."""
import json

from solarframe import bridge
from sample_project import SAMPLE


def call(method, path, body=""):
    out = json.loads(bridge.call(method, path, body))
    return out["status"], out["body"]


def test_health_and_site():
    st, body = call("GET", "/v1/health")
    assert st == 200 and json.loads(body)["ok"] is True
    st, body = call("GET", "/v1/site?lat=17.385&lon=78.4867")
    assert st == 200 and json.loads(body)["basicWindSpeed"]["vb"] == 44


def test_errors_are_json_with_status():
    st, body = call("GET", "/v1/site?lat=51&lon=0")
    assert st == 400 and "India" in json.loads(body)["error"]
    assert call("GET", "/v1/nope")[0] == 404
    assert call("POST", "/v1/evaluate", "not json")[0] == 400


def test_design_then_exports_through_the_same_door():
    st, body = call("POST", "/v1/evaluate", json.dumps(SAMPLE))
    d = json.loads(body)
    assert st == 200 and d["state"] == "pass" and d["designId"]
    st, csv = call("GET", "/v1/designs/%s/bom.csv" % d["designId"])
    assert st == 200 and csv.startswith("Block,Sr. No.")
    st, std = call("GET", "/v1/designs/%s/staad.std?block=1" % d["designId"])
    assert st == 200 and "STAAD SPACE" in std


def test_cad_and_pvsyst_exports_and_structure():
    import copy
    import json
    from solarframe import bridge
    from sample_project import SAMPLE
    p = copy.deepcopy(SAMPLE)
    p["parts"][0]["rot"] = 10.0                   # a roof that is not square to the sheet
    st, _, body, _ = bridge.handle("POST", "/v1/evaluate", json.dumps(p))
    d = json.loads(body)
    assert st == 200 and d["state"] in ("pass", "fail") and d["summary"]["modules"] > 0
    # the real frame: every table has members, all inside a sensible box above the roof
    tabs = d["structure"]["tables"]
    assert tabs and all(t["members"] for t in tabs)
    assert all(m[0] in (0, 1, 2, 3) and -1 <= m[3] <= 6 and -1 <= m[6] <= 6 for t in tabs for m in t["members"])
    did = d["designId"]
    st, ct, dxf_txt, fn = bridge.handle("GET", "/v1/designs/%s/plan.dxf" % did)
    assert st == 200 and fn.endswith(".dxf") and dxf_txt.rstrip().endswith("EOF")
    assert dxf_txt.count("3DFACE") >= d["summary"]["modules"] and "COLUMN" in dxf_txt and "DIMENSIONS" in dxf_txt
    lines = dxf_txt.split("\n")
    assert len(lines) % 2 == 1                    # group-code / value pairs, then the trailing newline
    st, _, dae, fn = bridge.handle("GET", "/v1/designs/%s/scene.dae" % did)
    assert st == 200 and "<COLLADA" in dae
    st, _, csv, _ = bridge.handle("GET", "/v1/designs/%s/shading-factors.csv" % did)
    assert st == 200 and csv.startswith("# SolarFrame")


def test_shading_reports_electrical_and_diffuse_loss():
    import copy
    import json
    from solarframe import bridge
    from sample_project import SAMPLE
    st, _, body, _ = bridge.handle("POST", "/v1/shading", json.dumps(copy.deepcopy(SAMPLE)))
    r = json.loads(body)
    assert st == 200 and r["state"] == "ok"
    assert r["electricalLossPct"] >= r["totalLossPct"] >= 0          # bypass-diode loss is never below the plain shaded share
    assert 0 <= r["diffuseLossPct"] < 30 and r["settings"]["stepHours"] == 0.5
    assert abs(r["totalWithDiffusePct"] - ((1 - r["diffuseFraction"]) * r["totalLossPct"] + r["diffuseFraction"] * r["diffuseLossPct"])) < 1e-9


def test_rotated_part_keeps_modules_inside_the_roof():
    import copy
    from solarframe import pipeline, survey
    from sample_project import SAMPLE
    p = copy.deepcopy(SAMPLE)
    p["parts"][0]["rot"] = 25.0
    res = survey.calc(pipeline.survey_input(p))
    assert res["state"] == "ok" and res["modules"] > 0
    from solarframe import place
    poly = survey.part_rect(p["parts"][0])
    assert poly[1][1] != poly[0][1]                       # really turned
    for tb in res["tables"]:
        for c in tb["cells"]:
            ctr = [sum(q[0] for q in c) / 4, sum(q[1] for q in c) / 4]
            assert place.in_poly(ctr, poly)


def test_walkway_keeps_modules_off_strip_without_extra_clearance():
    import copy
    from solarframe import pipeline, survey
    from sample_project import SAMPLE
    p = copy.deepcopy(SAMPLE)
    p["obstacles"].append({"name": "Walkway 1", "shape": "rect", "x": 2.0, "y": 0.0, "w": 1.0, "d": 20.0, "h": 0.05, "base": 0})
    r = survey.calc(pipeline.survey_input(p))
    for tb in r["tables"]:
        for c in tb["cells"]:
            xs = [q[0] for q in c]
            assert not (max(xs) > 2.0 + 1e-6 and min(xs) < 3.0 - 1e-6)


def test_many_tables_and_no_tables_report_clearly_instead_of_crashing():
    import copy, time
    from solarframe import pipeline
    from sample_project import SAMPLE
    # a roof cut into many strips by walkways gives many tables; it must still design
    p = copy.deepcopy(SAMPLE)
    for i in range(6):
        p["obstacles"].append({"name": "Walkway %d" % (i + 1), "shape": "rect", "x": 1.0 + i * 3.0, "y": 0.0, "w": 0.6, "d": 40.0, "h": 0.05, "base": 0})
    t = time.time(); out = pipeline.evaluate(p)
    assert out["state"] in ("pass", "fail", "missing"), out["state"]
    # a roof that is all obstacle has no tables: a message, never a KeyError
    q = copy.deepcopy(SAMPLE)
    q["obstacles"].append({"name": "Everything", "shape": "rect", "x": -50, "y": -50, "w": 200, "d": 200, "h": 3.0, "base": 0})
    out = pipeline.evaluate(q)
    assert out["state"] == "missing" and out["missing"]
