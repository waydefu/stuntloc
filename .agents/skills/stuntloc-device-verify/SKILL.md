---
name: stuntloc-device-verify
description: >-
  Run on-device verification for StuntLoc on the POCO F8 Ultra using Termux native
  adb (-P 5038), debug intents, dumpsys location/services/power checks, and honest
  PASS/NOT_RUN evidence recording.
---

# StuntLoc On-Device Verification Runbook

## Environment Rules
- Use Termux native ADB on port `5038` only (never touch `5037`, never run `logcat -c`):
  - `PORT=$(f8-adb-port)`
  - `ADB="env HOME=/data/data/com.termux/files/home /data/data/com.termux/files/usr/bin/adb -P 5038 -s 127.0.0.1:$PORT"`
- Never install experimental APKs over `com.termux.x11`. Target package is strictly `dev.stuntloc`.
- Under AGY, `adb install` is blocked by F8 redline hook (`ask -> deny`): ask the user to run the single install command in terminal.
- HyperOS blocks programmatic taps; ask the user for manual UI screenshots (`/sdcard/Pictures/Screenshots`) or drive debug actions via `MainActivity` debug intents.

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
