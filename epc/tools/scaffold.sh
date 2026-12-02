#!/usr/bin/env bash
# Generates native platform folders for SolarFrame EPC and applies permissions + signing.
set -euo pipefail
PLATFORMS="${1:-android}"
flutter create --project-name solarframe_epc --org com.solarframe --platforms="$PLATFORMS" --no-pub .
rm -f test/widget_test.dart

if [[ "$PLATFORMS" == *android* ]]; then
python3 - <<'PY'
import re, os
p = 'android/app/src/main/AndroidManifest.xml'
s = open(p, encoding='utf-8').read()
s = re.sub(r'android:label="[^"]*"', 'android:label="SolarFrame EPC"', s, count=1)
extra = '''
    <uses-permission android:name="android.permission.INTERNET"/>
    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION"/>
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"/>
    <uses-permission android:name="android.permission.CAMERA"/>
    <uses-permission android:name="android.permission.READ_MEDIA_IMAGES"/>
    <uses-permission android:name="android.permission.READ_MEDIA_VIDEO"/>
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32"/>'''
if 'android.permission.CAMERA' not in s:
    s = re.sub(r'(<manifest[^>]*>)', lambda m: m.group(1) + extra, s, count=1)
open(p, 'w', encoding='utf-8').write(s)
kts = 'android/app/build.gradle.kts'
if os.path.exists(kts):
    with open(kts, 'a', encoding='utf-8') as f:
        f.write('''

android {
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("../signing/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}
''')
else:
    g = 'android/app/build.gradle'
    s = open(g, encoding='utf-8').read()
    s = s.replace('android {\n', """android {
    signingConfigs {
        debug {
            storeFile rootProject.file('../signing/debug.keystore')
            storePassword 'android'
            keyAlias 'androiddebugkey'
            keyPassword 'android'
        }
    }
    lint {
        checkReleaseBuilds false
        abortOnError false
    }
""", 1)
    open(g, 'w', encoding='utf-8').write(s)
PY
fi

if [[ "$PLATFORMS" == *ios* ]]; then
python3 - <<'PY'
p = 'ios/Runner/Info.plist'
s = open(p, encoding='utf-8').read()
add = ('\t<key>NSLocationWhenInUseUsageDescription</key>\n\t<string>Your location pins the site on the survey and the project.</string>\n'
       '\t<key>NSCameraUsageDescription</key>\n\t<string>The camera records site photos and videos for the survey and construction progress.</string>\n'
       '\t<key>NSPhotoLibraryUsageDescription</key>\n\t<string>Photos from your library can be attached to survey and construction stages.</string>\n')
if 'NSCameraUsageDescription' not in s:
    s = s.replace('</dict>\n</plist>', add + '</dict>\n</plist>')
    open(p, 'w', encoding='utf-8').write(s)
PY
fi
if [[ "$PLATFORMS" == *web* ]]; then
  sed -i.bak 's#<title>solarframe_epc</title>#<title>SolarFrame EPC</title>#' web/index.html || true
fi
