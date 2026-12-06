---
name: stuntloc-device-verify
description: >-
  Run on-device verification for StuntLoc over adb: debug intents, dumpsys
  location/services/power checks, and honest PASS/NOT_RUN evidence recording.
---

# StuntLoc On-Device Verification Runbook

## Environment Rules
- Host-specific adb setup and red lines live in the untracked `local/HOST.md` of the main checkout. Read it first when it exists; it overrides the generic defaults below.
- Put the full adb command, pinned to one device, in `ADB` (e.g. `ADB="adb -s <serial>"`). Never restart or kill the adb server, never run `logcat -c`.
- Target package is strictly `dev.stuntloc`; never install over, stop or reconfigure other apps.
- If the agent's `adb install` is blocked by a host hook, ask the user to run the single `adb install -r` command.
- Some OEM builds (e.g. HyperOS) block injected taps: ask the user for manual UI screenshots, or drive debug actions via `MainActivity` debug intents.

## Standard Verification Flow
1. **Confirm install & permissions** (read-only; do not mutate user `appops`/`POST_NOTIFICATIONS` without explicit consent):
   - `$ADB shell dumpsys package dev.stuntloc | grep -E "lastUpdateTime|ACCESS_FINE_LOCATION|POST_NOTIFICATIONS"`
   - `$ADB shell appops get dev.stuntloc android:mock_location`
2. **Normal start/stop & rapid restart** (launch Activity once first so `onNewIntent` receives debug extras):
   - Start: `$ADB shell am start -n dev.stuntloc/.MainActivity -f 0x20000000 --es debug start`
   - Verify `[mock]` providers (`dumpsys location`), `isForeground=true types=0x8` (`dumpsys activity services dev.stuntloc`), and `probe at push 0: Verified` (`logcat -d -s MockService:V MockProbe:V`).
   - Stop: `$ADB shell am start -n dev.stuntloc/.MainActivity -f 0x20000000 --es debug stop`
   - Confirm zero `[mock]` providers, zero running service, zero ongoing notification, and released `stuntloc:push` wakelock.
3. **Force-stop recovery (STL-11)**:
   - While running, execute `$ADB shell am force-stop dev.stuntloc`; inspect `dumpsys location` (record whether `[mock]` persists), relaunch `dev.stuntloc/.MainActivity`, and verify `removeLeftovers()` restores real providers with zero cleanup errors.
4. **Evidence recording**:
   - Record concrete timestamps, commit SHA, `PASS` evidence, and explicit `NOT_RUN` items (with reason) in `DESIGN.md §8` and `docs/reviews/2026-12-03-v3-delivery-roadmap.md`.
