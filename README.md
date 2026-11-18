# SolarFrame

Preliminary structural design for rooftop solar in India. Draw the roof, and SolarFrame lays out the modules, estimates
wind loads (IS 875 Part 3), picks the lightest steel sections that pass IS 800 checks, solves every table as a 3D frame
(second-order P-delta), runs a near-shading study and counts the steel for fabrication.

It is a standalone application: an **Android app written in Kotlin (Jetpack Compose)** with all the engineering in
**Python**, which runs inside the app (or, optionally, on a server you run). It has no accounts, no cloud services and no connection to any other product.

> **Preliminary only.** Wind coefficients and sections are estimates until a qualified structural engineer confirms them.
> Nothing here is approved for construction. The app and the API both say so with every result.

```
android/        Kotlin + Jetpack Compose app (Project, Roof, Design, Shading, BOM)
solarframe/     Python engines and the REST API
tests/          Python tests (engines against recorded reference output, API, whole-design pipeline)
```

## Install on your phone (from GitHub)

1. On the phone, open the repository's **Releases** page and the release called **SolarFrame (latest build)**.
2. Tap **SolarFrame.apk** to download it, then open it. Android asks once to allow installing apps from your browser
   or file manager: allow it, then tap Install.
3. Open SolarFrame. By default it calculates **on the phone itself**; no server and no internet are needed.
   (A full design can take about a minute on a phone. The gear icon lets you use a faster server instead.)

Every push to `main` rebuilds the app (after the Python tests pass) and replaces that release, so the latest version is
always there. Builds use one fixed signing key, so a new APK installs over the old one and keeps your project.

## Run the server

```
pip install -r requirements.txt
python -m solarframe.api --host 0.0.0.0 --port 8080
```

| Call | Purpose |
| --- | --- |
| `GET /v1/health` | is the server up |
| `GET /v1/site?lat=&lon=` | wind speed and tilt estimate for a location in India |
| `POST /v1/evaluate` | whole design for a project (JSON below); returns a `designId` |
| `POST /v1/shading` | near-shading loss, monthly bars and hour-by-month heatmap |
| `GET /v1/designs/<id>/bom.csv` | fabrication bill of materials |
| `GET /v1/designs/<id>/staad.std?block=0` | STAAD.Pro command file for one table |

A project is plain JSON (the app builds it for you):

```json
{"name": "Residence", "location": {"lat": 17.385, "lon": 78.4867}, "buildingHeightM": 12, "parapetM": 1,
 "module": {"lengthMm": 2278, "widthMm": 1134, "watt": 615},
 "array": {"tiltDeg": 15, "rows": 2, "sheetTopDeg": 20},
 "parts": [{"name": "Main", "x": 0, "y": 0, "w": 16, "d": 20, "kind": "table", "level": 0}],
 "obstacles": [{"name": "Tank", "shape": "round", "x": 12, "y": 12, "w": 2, "h": 2}]}
```

Anything you leave out (basic wind speed, tilt, coefficients, spacings) falls back to a documented default, and the
answer lists every assumption it made under `notes`.

## Build the Android app

Open `android/` in Android Studio (Ladybug or newer). It creates the Gradle wrapper and downloads the SDK pieces.
Then set the server address in the app (the gear icon):

* emulator: `http://10.0.2.2:8080` (the default)
* phone on the same Wi-Fi: `http://<your computer's address>:8080`, with the server started using `--host 0.0.0.0`

Traffic is plain HTTP so a LAN server works without certificates. If you host the server on the internet, put it behind
HTTPS and use the `https://` address.

## Tests

```
python -m pytest -q tests          # engines, API and whole-design pipeline
bash android/tools/run-smoke.sh    # compiles the app's Kotlin data layer and runs it against a live server
```

`tests/golden/` holds reference output recorded from an earlier independent implementation of the same engineering
(frame solver, thin-wall sections, IS 800 / IS 875 checks, shading, BOM, STAAD export). The Python engines are compared
against it number by number.

The Compose screens need the Android SDK to compile and could not be built where this was written; the Kotlin data layer
(models, JSON parsing, HTTP client) is compiled and tested by the smoke script.

## Building the APK from a terminal

With the Android SDK installed (`ANDROID_HOME` set) and internet access:

```
cd android
gradle wrapper --gradle-version 8.10.2     # once, creates gradlew
./gradlew assembleDebug                    # app/build/outputs/apk/debug/app-debug.apk
```
