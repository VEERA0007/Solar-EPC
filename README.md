# Solar EPC

Site-specific rooftop solar engineering and fabrication design: location and roof drawing to 3D design, structure details and STAAD-style analysis.

Solar EPC is the Engineering (EPC) part of GenSolar Pro, built as its own app. It ships for Android (`com.gensolar.epc`), the web, Windows (Tauri) and iOS (Capacitor), and signs in with the same Firebase project as GenSolar Pro.

- App pages and engines: `gensolar-android-project/gensolar-android/app/src/main/assets/` (`index.html`, `epc-*.js`, `dpr-module.js`).
- Website build: `node web/build-web.mjs` (output `web/dist`).
- Tests: `node tests/epc-*-test.js` (engines) and `node tests/epc-*-smoke.mjs`, `node tests/web-shim-smoke.mjs` (browser).

## Sign-in needs one file from you

Firebase phone sign-in needs a `google-services.json` that lists the package `com.gensolar.epc`. Until it is added at `gensolar-android-project/gensolar-android/app/google-services.json` the Android app still builds and runs, with sign-in switched off. Register the Android app `com.gensolar.epc` (and a web app for the website) in the `gensolar-pro` Firebase project, then replace the file and update `web/firebase-config.js` if the web app id changes.

## Rules the engineering follows

Accuracy first, roof survey overrides satellite estimates, wind and shading engines are separate, nothing is auto-approved, and structural output is preliminary until a structural engineer signs off.
