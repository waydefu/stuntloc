#!/bin/bash
# Builds the debug APK. On an ordinary x86-64 machine `./gradlew :app:assembleDebug` is all you need; this wrapper
# exists for building on an aarch64 Linux host (e.g. a phone running a Linux userland).
#
# aapt2: AGP downloads an x86-64 aapt2 from Maven, which cannot run on aarch64. Point STUNTLOC_AAPT2 at a native
# aapt2 that can read the API 37 resource table (2.20+; Debian's 2.19 fails with "RES_TABLE_TYPE_TYPE entry offsets
# overlap"). Termux's aapt2 works when run with its own libraries on LD_LIBRARY_PATH.
#
# STUNTLOC_GRADLE: a local Gradle 9.7 to use instead of ./gradlew (which downloads one on first run).
# STUNTLOC_RUNNER: optional command to run Gradle through, e.g. a job queue that guards free memory.
# --no-daemon so no Gradle daemon is left holding RAM afterwards.
set -euo pipefail
cd "$(dirname "$0")/.."
args=(--no-daemon --console=plain)
[ -n "${STUNTLOC_AAPT2:-}" ] && args+=("-Pandroid.aapt2FromMavenOverride=$STUNTLOC_AAPT2")
exec ${STUNTLOC_RUNNER:-} "${STUNTLOC_GRADLE:-./gradlew}" "${args[@]}" "${@:-:app:assembleDebug}"
