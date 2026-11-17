"""The HTTP layer the JavaScript stubs talk to."""
import math

import pytest

flask = pytest.importorskip("flask")
from solar_epc import server  # noqa: E402


@pytest.fixture(scope="module")
def client():
    return server.create_app(None).test_client()


def call(client, engine, fn, args):
    r = client.post("/api/call", data=server_json({"engine": engine, "fn": fn, "args": args}),
                    content_type="text/plain")
    return r.status_code, server.decode(r.get_json(force=True))


def server_json(o):
    import json
    return json.dumps(server.encode(o))


def test_health(client):
    j = client.get("/api/health").get_json()
    assert j["ok"] and "EPCFem" in j["engines"] and "EPCSurvey" in j["engines"]


def test_call_and_constants(client):
    st, j = call(client, "EPCAuto", "tiltFor", [17.4])
    assert st == 200 and j["result"] == 13
    assert "LAD" in client.get("/api/constants/EPCAuto").get_json()


def test_nan_and_infinity_cross_the_wire(client):
    st, j = call(client, "EPCAuto", "k2", [0, 1])           # NaN in JS
    assert st == 200 and math.isnan(j["result"])


def test_unknown_function_is_an_error_not_a_crash(client):
    st, j = call(client, "EPCFem", "nope", [])
    assert st >= 400 and j.get("error")
