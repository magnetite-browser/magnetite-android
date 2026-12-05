#!/usr/bin/env bash
# Run the UI tests on the emulator or device adb sees, each class with an app
# without data, and fetch the pictures they took.
# Usage: scripts/test.sh [directory for the pictures] [class…]
# The demo sync server must run on this machine (see README), on port
# DEMO_PORT (8787 unless set).
set -euo pipefail
cd "$(dirname "$0")/.."
APP=org.magnetitebrowser.android
SHOTS="${1:-build/shots}"
shift || true
CLASSES=("$@")
if [ ${#CLASSES[@]} -eq 0 ]; then
  for file in app/src/androidTest/java/org/magnetitebrowser/android/*Test.kt; do
    CLASSES+=("$(basename "$file" .kt)")
  done
fi

./gradlew -q installDebug installDebugAndroidTest
# The core only talks to a server without https on localhost. The tests
# ask the device's port 8787, which leads to this machine's DEMO_PORT.
adb reverse tcp:8787 "tcp:${DEMO_PORT:-8787}" > /dev/null
mkdir -p "$SHOTS"
failed=0
for class in "${CLASSES[@]}"; do
  adb shell pm clear "$APP" > /dev/null
  out="$(adb shell am instrument -w -e class "$APP.$class" "$APP.test/androidx.test.runner.AndroidJUnitRunner")"
  echo "$out"
  for shot in $(adb shell run-as "$APP" ls files/shots 2> /dev/null | tr -d '\r'); do
    adb exec-out run-as "$APP" cat "files/shots/$shot" > "$SHOTS/$shot"
  done
  # `am instrument` does not fail when a test does.
  grep -q '^OK (' <<< "$out" || failed=1
done
exit $failed
