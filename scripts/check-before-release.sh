#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

# Match CI rather than silently testing only a newer emulator or a connected phone.
if [[ -z ${ANDROID_SERIAL:-} || $ANDROID_SERIAL != emulator-* ]]; then
    echo 'Select a running Android 10 emulator: ANDROID_SERIAL=emulator-5580 bash scripts/check-before-release.sh' >&2
    exit 1
fi
api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
abi=$(adb shell getprop ro.product.cpu.abi | tr -d '\r')
if [[ $api != 29 || $abi != x86_64 ]]; then
    echo "CI requires Android API 29 / x86_64; selected device is API $api / $abi." >&2
    exit 1
fi

./gradlew assembleDebug assembleDebugAndroidTest lintDebug
node --test scripts/test-bump-version.js
python -m unittest discover -s scripts -p 'test_*.py' -v
bash scripts/run-android-regressions.sh
