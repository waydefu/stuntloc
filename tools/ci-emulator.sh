#!/usr/bin/env bash
# Boots a headless emulator of the given API level and runs the instrumented tests on it. For CI: it creates an AVD named
# stuntloc-ci in the SDK of $ANDROID_HOME and needs /dev/kvm. Usage: tools/ci-emulator.sh 31
set -euo pipefail

api="${1:?usage: tools/ci-emulator.sh <api level>}"
cd "$(dirname "$0")/.."
image="system-images;android-$api;default;x86_64"
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
adb="$ANDROID_HOME/platform-tools/adb"
out=build/ci-emulator
# Named outright: left to their defaults on GitHub's runners, the emulator did not find the AVD avdmanager had made.
export ANDROID_AVD_HOME="$PWD/$out/avd"
mkdir -p "$ANDROID_AVD_HOME"

yes | "$tools/sdkmanager" --licenses >/dev/null 2>&1 || true
"$tools/sdkmanager" --install "$image" emulator platform-tools >"$out/sdkmanager.log"
echo no | "$tools/avdmanager" --silent create avd --force --name stuntloc-ci --package "$image" --device pixel_6

"$ANDROID_HOME/emulator/emulator" -avd stuntloc-ci -no-window -no-audio -no-boot-anim -no-snapshot \
    -gpu swiftshader_indirect >"$out/emulator.log" 2>&1 &
emulator=$!
finish() {
    # Bounded: with no device adb waits for one forever, and the job hangs until its time limit.
    timeout 30 "$adb" logcat -d >"$out/logcat.txt" 2>/dev/null || true
    kill "$emulator" 2>/dev/null || true
}
trap finish EXIT

sleep 5
kill -0 "$emulator" 2>/dev/null || { echo "emulator stopped at once"; tail -n 40 "$out/emulator.log"; exit 1; }
# shellcheck disable=SC2016 # expanded on the device
timeout 300 "$adb" wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done' ||
    { echo "emulator did not boot in 5 minutes"; tail -n 40 "$out/emulator.log"; exit 1; }
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
    "$adb" shell settings put global "$scale" 0
done

./gradlew :app:connectedDebugAndroidTest --no-daemon
