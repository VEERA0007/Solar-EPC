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
