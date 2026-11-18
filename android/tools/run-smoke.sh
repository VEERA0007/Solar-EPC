#!/usr/bin/env bash
# Compile the Kotlin data layer with the Kotlin compiler bundled in Gradle and run it against a fresh Python server.
set -euo pipefail
cd "$(dirname "$0")/../.."
G="${GRADLE_HOME:-$(dirname "$(dirname "$(readlink -f "$(which gradle)")")")}/lib"
KC="$G/kotlin-compiler-embeddable-2.0.21.jar:$G/kotlin-stdlib-2.0.21.jar:$G/kotlin-script-runtime-2.0.21.jar:$G/kotlin-reflect-2.0.21.jar:$G/trove4j-1.0.20200330.jar:$G/kotlin-daemon-embeddable-2.0.21.jar:$G/annotations-24.0.1.jar:$G/kotlinx-coroutines-core-jvm-1.6.4.jar"
CP="$G/kotlinx-coroutines-core-jvm-1.6.4.jar:$G/kotlinx-serialization-core-jvm-1.6.2.jar:$G/kotlinx-serialization-json-jvm-1.6.2.jar:$G/kotlin-stdlib-2.0.21.jar"
OUT="$(mktemp -d)"
java -cp "$KC" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$CP" -d "$OUT" \
  $(ls android/app/src/main/kotlin/com/solarframe/app/data/*.kt | grep -v "Store.kt\|LocalEngine.kt") android/tools/ApiSmoke.kt
python -m solarframe.api --port 8089 >"$OUT/server.log" 2>&1 &
SRV=$!; trap 'kill $SRV 2>/dev/null || true' EXIT
for _ in $(seq 1 40); do curl -s localhost:8089/v1/health >/dev/null && break; sleep 0.25; done
java -cp "$OUT:$CP" ApiSmokeKt "http://127.0.0.1:8089"
