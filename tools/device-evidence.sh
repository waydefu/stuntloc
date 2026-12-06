#!/usr/bin/env bash
# Read-only on-device evidence collector for StuntLoc.
# Inject ADB via environment (e.g. ADB="env HOME=... adb -P 5038 -s 127.0.0.1:$PORT").
# Never touches port 5037, never clears logcat, never installs APKs, never mutates permissions/settings.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RUN_TESTS=0
TAKE_SCREENSHOTS=0
OUT_DIR=""

usage() {
    cat <<'EOF'
Usage: tools/device-evidence.sh [--run-tests] [--screenshots] [--out DIR]

Options:
  --run-tests     Run instrumentation tests if dev.stuntloc.test is already installed.
  --screenshots   Capture PNG screenshots via screencap -p (standby & launched states).
  --out DIR       Override output directory (default: build/device-evidence/<timestamp>).
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --run-tests)
            RUN_TESTS=1
            shift
            ;;
        --screenshots)
            TAKE_SCREENSHOTS=1
            shift
            ;;
        --out)
            [[ $# -ge 2 ]] || { echo "Missing value for --out" >&2; exit 2; }
            OUT_DIR="$2"
            shift 2
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            echo "Unknown option: $1" >&2
            usage >&2
            exit 2
            ;;
    esac
done

read -r -a ADB_CMD <<< "${ADB:-adb}"
adb_exec() {
    "${ADB_CMD[@]}" "$@"
}

TS="$(date -u +%Y%m%dT%H%M%SZ)"
if [[ -z "$OUT_DIR" ]]; then
    OUT_DIR="$ROOT/build/device-evidence/$TS"
fi
mkdir -p "$OUT_DIR"

PKG="dev.stuntloc"
TEST_PKG="dev.stuntloc.test"
MAIN_COMPONENT="$PKG/.MainActivity"

adb_exec get-state >/dev/null

{
    echo "timestamp_utc=$TS"
    echo "git_head=$(git -C "$ROOT" rev-parse HEAD 2>/dev/null || echo unknown)"
    echo "git_dirty=$(git -C "$ROOT" status --short 2>/dev/null | wc -l | tr -d ' ')"
    echo
    echo "=== Device Model & OS ==="
    echo "manufacturer=$(adb_exec shell getprop ro.product.manufacturer | tr -d '\r')"
    echo "model=$(adb_exec shell getprop ro.product.model | tr -d '\r')"
    echo "device=$(adb_exec shell getprop ro.product.device | tr -d '\r')"
    echo "android_release=$(adb_exec shell getprop ro.build.version.release | tr -d '\r')"
    echo "android_sdk=$(adb_exec shell getprop ro.build.version.sdk | tr -d '\r')"
    echo "build_fingerprint=$(adb_exec shell getprop ro.build.fingerprint | tr -d '\r')"
    echo
    echo "=== Display & Accessibility Settings ==="
    adb_exec shell wm size | tr -d '\r'
    adb_exec shell wm density | tr -d '\r'
    echo "font_scale=$(adb_exec shell settings get system font_scale | tr -d '\r')"
    echo "animator_duration_scale=$(adb_exec shell settings get global animator_duration_scale | tr -d '\r')"
    adb_exec shell dumpsys display | grep -E "mBaseDisplayInfo|DisplayDeviceInfo|renderFrameRate|supportedModes|fps" | head -n 20 | tr -d '\r' || true
    echo
    echo "=== Installed Package ==="
    APK_PATH="$(adb_exec shell pm path "$PKG" | head -n 1 | sed 's/^package://;s/\r//g')"
    echo "apk_path=${APK_PATH:-NOT_INSTALLED}"
    if [[ -n "$APK_PATH" ]]; then
        echo "apk_sha256=$(adb_exec shell sha256sum "$APK_PATH" | tr -d '\r')"
        adb_exec shell dumpsys package "$PKG" | grep -E "versionCode=|versionName=|firstInstallTime=|lastUpdateTime=" | tr -d '\r' || true
    fi
    echo
    echo "=== Battery & Thermal ==="
    adb_exec shell dumpsys battery | grep -E "level:|temperature:|status:|powered:" | tr -d '\r' || true
    adb_exec shell dumpsys thermalservice | head -n 40 | tr -d '\r' || true
} > "$OUT_DIR/device-info.txt"

summarize_metric() {
    local label="$1"
    local metric="$2"
    shift 2
    local values=("$@")
    if [[ ${#values[@]} -eq 0 ]]; then
        echo "${label}_${metric}=NONE"
        return
    fi
    printf '%s\n' "${values[@]}" | sort -n | awk -v lbl="$label" -v met="$metric" '
        { a[NR] = $1; sum += $1 }
        END {
            if (NR == 0) exit
            mid = (NR % 2 == 1) ? a[(NR + 1) / 2] : (a[NR / 2] + a[NR / 2 + 1]) / 2.0
            printf "%s_%s_n=%d min=%d median=%.1f max=%d mean=%.1f\n", lbl, met, NR, a[1], mid, a[NR], sum / NR
        }
    '
}

COLD_TOTAL=()
COLD_WAIT=()
WARM_TOTAL=()
WARM_WAIT=()

{
    echo "=== Cold Start (am force-stop + am start -W, N=5) ==="
    for i in 1 2 3 4 5; do
        adb_exec shell am force-stop "$PKG" >/dev/null
        sleep 1
        out="$(adb_exec shell am start -W -n "$MAIN_COMPONENT" | tr -d '\r')"
        echo "--- cold run $i ---"
        echo "$out"
        t="$(printf '%s\n' "$out" | awk -F': ' '/^TotalTime:/ { print $2; exit }')"
        w="$(printf '%s\n' "$out" | awk -F': ' '/^WaitTime:/ { print $2; exit }')"
        [[ -n "$t" ]] && COLD_TOTAL+=("$t")
        [[ -n "$w" ]] && COLD_WAIT+=("$w")
    done

    if [[ "$TAKE_SCREENSHOTS" -eq 1 ]]; then
        mkdir -p "$OUT_DIR/screenshots"
        sleep 1
        adb_exec exec-out screencap -p > "$OUT_DIR/screenshots/home-standby.png"
    fi

    # Capture idle memory footprint right after cold launch.
    {
        echo "=== dumpsys meminfo (post-cold-launch idle) ==="
        adb_exec shell dumpsys meminfo "$PKG" | tr -d '\r' || true
        echo
    } > "$OUT_DIR/meminfo.txt"

    echo
    echo "=== Warm Start (HOME intent + am start -W, N=5) ==="
    for i in 1 2 3 4 5; do
        adb_exec shell am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null
        sleep 1
        out="$(adb_exec shell am start -W -n "$MAIN_COMPONENT" | tr -d '\r')"
        echo "--- warm run $i ---"
        echo "$out"
        t="$(printf '%s\n' "$out" | awk -F': ' '/^TotalTime:/ { print $2; exit }')"
        w="$(printf '%s\n' "$out" | awk -F': ' '/^WaitTime:/ { print $2; exit }')"
        [[ -n "$t" ]] && WARM_TOTAL+=("$t")
        [[ -n "$w" ]] && WARM_WAIT+=("$w")
    done

    if [[ "$TAKE_SCREENSHOTS" -eq 1 ]]; then
        sleep 1
        adb_exec exec-out screencap -p > "$OUT_DIR/screenshots/home-after-launch.png"
    fi

    echo
    echo "=== Summary ==="
    summarize_metric "cold" "TotalTime_ms" "${COLD_TOTAL[@]}"
    summarize_metric "cold" "WaitTime_ms" "${COLD_WAIT[@]}"
    summarize_metric "warm" "TotalTime_ms" "${WARM_TOTAL[@]}"
    summarize_metric "warm" "WaitTime_ms" "${WARM_WAIT[@]}"
} > "$OUT_DIR/startup.txt"

{
    echo "=== dumpsys meminfo (post-warm-launches) ==="
    adb_exec shell dumpsys meminfo "$PKG" | tr -d '\r' || true
    echo
    echo "=== dumpsys activity services ==="
    adb_exec shell dumpsys activity services "$PKG" | tr -d '\r' || true
} >> "$OUT_DIR/meminfo.txt"

{
    echo "=== dumpsys gfxinfo framestats ==="
    adb_exec shell dumpsys gfxinfo "$PKG" framestats | tr -d '\r' || true
} > "$OUT_DIR/gfxinfo.txt"

if [[ "$RUN_TESTS" -eq 1 ]]; then
    {
        if adb_exec shell pm path "$TEST_PKG" >/dev/null 2>&1; then
            echo "=== am instrument -w $TEST_PKG/androidx.test.runner.AndroidJUnitRunner ==="
            adb_exec shell am instrument -w "$TEST_PKG/androidx.test.runner.AndroidJUnitRunner" | tr -d '\r'
        else
            echo "NOT_RUN: $TEST_PKG is not installed on device (adb install is deliberately omitted)."
        fi
    } > "$OUT_DIR/instrumentation.txt"
fi

echo "Device evidence written to: $OUT_DIR"
