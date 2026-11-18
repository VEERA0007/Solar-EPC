"""The REST API and the whole-design pipeline."""
import pytest

pytest.importorskip("flask")
from solarframe import api  # noqa: E402
from sample_project import SAMPLE  # noqa: E402


@pytest.fixture(scope="module")
def client():
    return api.create_app().test_client()


@pytest.fixture(scope="module")
def design(client):
    r = client.post("/v1/evaluate", json=SAMPLE)
    assert r.status_code == 200
    return r.get_json()


def test_health(client):
    assert client.get("/v1/health").get_json()["ok"] is True


def test_site_estimate(client):
    j = client.get("/v1/site?lat=17.385&lon=78.4867").get_json()
    assert j["basicWindSpeed"]["vb"] == 44 and 8 <= j["suggestedTiltDeg"] <= 22
    assert client.get("/v1/site?lat=51&lon=0").status_code == 400
    assert client.get("/v1/site").status_code == 400


def test_missing_inputs_are_listed_not_crashed(client):
    j = client.post("/v1/evaluate", json={"name": "x"}).get_json()
    assert j["state"] == "missing" and any("Latitude" in m for m in j["missing"])


def test_bad_body(client):
    assert client.post("/v1/evaluate", data="not json", content_type="text/plain").status_code == 400


def test_design_passes_and_is_sized(design):
    assert design["state"] == "pass"
    d = design["design"]
    assert d["level"] >= 0 and d["purlin"]["type"] == "RHS" and d["column"]["type"] == "CHS"
    s = design["summary"]
    assert s["modules"] == 50 and abs(s["kwp"] - 30.75) < 1e-9
    assert all(b["state"] == "pass" for b in design["blocks"])
    assert 0 < design["blocks"][0]["maxMemberUtilisation"] <= 1
    assert "PRELIMINARY" in design["disclaimer"]


def test_survey_geometry_is_returned_for_drawing(design):
    t = design["survey"]["tables"][0]
    assert len(t["cells"]) > 0 and len(t["cells"][0]) == 4


def test_json_has_no_nan(design):
    import json
    json.dumps(design, allow_nan=False)


def test_exports(client, design):
    did = design["designId"]
    csv = client.get("/v1/designs/%s/bom.csv" % did)
    assert csv.status_code == 200 and csv.data.decode().startswith("Block,Sr. No.")
    std = client.get("/v1/designs/%s/staad.std?block=0" % did)
    assert std.status_code == 200 and b"STAAD SPACE" in std.data and b"SolarFrame" in std.data
    assert client.get("/v1/designs/%s/staad.std?block=99" % did).status_code == 400
    assert client.get("/v1/designs/nope/bom.csv").status_code == 404


def test_shading(client):
    j = client.post("/v1/shading", json=SAMPLE).get_json()
    assert j["state"] == "ok" and 0 <= j["totalLossPct"] < 30
    assert len(j["heatmap"]) == 12 and len(j["tables"]) == 3


def test_obstacle_near_array_costs_more_shading(client):
    p = dict(SAMPLE)
    p["obstacles"] = [{"name": "Tower", "shape": "rect", "x": 7, "y": 9, "w": 2, "d": 2, "h": 14, "base": 0}]
    a = client.post("/v1/shading", json=SAMPLE).get_json()["totalLossPct"]
    b = client.post("/v1/shading", json=p).get_json()["totalLossPct"]
    assert b > a
