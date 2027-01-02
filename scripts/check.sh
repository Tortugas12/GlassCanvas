#!/usr/bin/env bash
# Every check, the same locally and in CI: the rule guard's tests, then this project's own checks.
set -euo pipefail
cd "$(dirname "$0")/.."
python3 -m unittest discover -q -s scripts/guard
version="$(tr -d '[:space:]' < VERSION)"
grep -q "versionName = \"$version\"" app/build.gradle.kts ||
  { echo "ERROR: VERSION is $version, but app/build.gradle.kts says something else."; exit 1; }
./gradlew testDebugUnitTest lintDebug assembleDebug --stacktrace
echo "All checks passed."
