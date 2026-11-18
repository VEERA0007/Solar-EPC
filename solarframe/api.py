"""SolarFrame REST API (Flask), for running the engines on a PC or a hosted server.

    python -m solarframe.api [--host 0.0.0.0] [--port 8080]

GET  /v1/health
GET  /v1/site?lat=17.385&lon=78.4867       wind-speed estimate, suggested tilt (an ESTIMATE, always confirm)
POST /v1/evaluate[?level=N]                full preliminary design for a project (see README); returns a designId
POST /v1/shading                           near-shading loss for a project's roof
GET  /v1/designs/<id>/bom.csv              fabrication BOM as CSV
GET  /v1/designs/<id>/staad.std?block=0    STAAD.Pro command file for one Layout block

All the logic lives in solarframe.bridge, which the Android app also uses to run on the phone itself.
"""
import argparse

from flask import Flask, Response, request

from . import bridge


def create_app():
    app = Flask(__name__)

    @app.after_request
    def cors(r):
        r.headers["Access-Control-Allow-Origin"] = "*"
        r.headers["Access-Control-Allow-Headers"] = "content-type"
        r.headers["Access-Control-Allow-Methods"] = "GET, POST, OPTIONS"
        return r

    @app.route("/v1/<path:rest>", methods=["GET", "POST", "OPTIONS"])
    def route(rest):
        if request.method == "OPTIONS":
            return ("", 204)
        path = "/v1/" + rest + ("?" + request.query_string.decode() if request.query_string else "")
        status, ctype, text, filename = bridge.handle(request.method, path, request.get_data(as_text=True))
        headers = {"Content-Disposition": 'attachment; filename="%s"' % filename} if filename else {}
        return Response(text, status=status, mimetype=ctype, headers=headers)

    return app


def main():
    ap = argparse.ArgumentParser(description="SolarFrame API server")
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=8080)
    a = ap.parse_args()
    create_app().run(host=a.host, port=a.port, threaded=True)


if __name__ == "__main__":
    main()
