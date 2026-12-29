# StuntLoc Memory Index (L1)

> Read on task start before opening L3 archives. Do not duplicate full specs here.

## Current Baseline (2026-12-29; main @ ecd57d0, 2026-12-22)
- **Main**: Post-v0.1.0 reliability/UI fixes (#47–78), open-source docs (#79–80), **v0.2.0** (#81: map-first Home replacing Picker/Route/Scenario sub-pages, route speed/bearing/altitude & recorded-pace GPX replay, saved places, Quick Settings `PushTileService`, Live Update route notification, haptics, API 33+ AGSL machined keys, landscape layout, `arm64-v8a` release APK, API 31/32 emulator CI, release workflow), and the `20-gpx-geo-data.md` file-name sync (#82) are merged. Issues #17–24 remain open. Confirm live main/checks before relying on this snapshot.
- **Merged implementation**: W0–W3.5 (#6–11), W4 (#13), W5 (#14–16), #12 memory, #25–29 W6/W7 baseline & candidates, #30–37 (v0.1.0), #47–80 (post-v0.1.0 fixes & governance docs), #81–82 (v0.2.0 map-first Home & agent rule sync); all 40/40 original STL IDs have merged repair coverage, not full device acceptance.
- **Current spec**: `DESIGN.md` §6.13 (map-first Home, 2026-12-22) supersedes §6.12.2 Home and removes the Picker/Route/Scenario pages; §6.12.1 tokens/machined keys, §6.12.5 amber dark map, and §6.12.8 system integration (tile, haptics, Live Update) remain active.
- **Device & emulator evidence**:
  - Pre-v0.2.0 physical device (Android 16 SDK 36, `1200×2608` 480dpi 120Hz, `font_scale=1.25`): W6 candidate `51e005c` (2026-12-04: cold start median 336 ms, idle PSS 275–281 MB, mock start/stop clean; full numbers in the [evidence register](../reviews/2026-12-04-w6-w7-evidence-register.md)), W7 #33 launcher icon confirmed, and signed R8 v0.1.0 `3ab2a76` (2026-12-06: permission dialogs, Developer options auto-open, picker→push, `gps`/`network` `[mock]` probe Verified, foreground service/notification, full Stop cleanup: DEVICE_VERIFIED).
  - v0.2.0 (#81, `50adb83`, 2026-12-22): JVM unit tests + lint PASS; `dev.stuntloc.ui` instrumented tests 34/34 PASS on Android 13 emulator and PASS on CI API 31 & 32 emulators; manual emulator smoke checks PASS on Android 12 (light-theme system bars) and Android 13 (map drag/fling/start/follow/stop, GPX import/play, geofence radius with IME, tile stop). Physical phone on v0.2.0: `NOT_RUN` (no device attached).
- **Remaining device NOT_RUN**: physical-phone verification of v0.2.0 (`arm64-v8a` release APK, map drag/fling/follow feel & GPU/power cost of map + AGSL machined keys, route speed/bearing/altitude received by another app, 100k+ point route playback, real-geocoder place search, Quick Settings tile on vendor panels/lock screen, haptics feel, Android 16 Live Update / HyperOS behaviour); TalkBack order & naming-sheet IME; glow 低 outdoor legibility; HyperOS honouring the mock-location row highlight; physical API 31/32 device; release (R8) profiling and 30-min endurance.
- **Release**: [v0.2.0](https://github.com/waydefu/stuntloc/releases/tag/v0.2.0) published 2026-12-22 from `0509864` (#81) via `.github/workflows/release.yml` (`arm64-v8a` only, 20.8 MB), signed with the same release keystore as [v0.1.0](https://github.com/waydefu/stuntloc/releases/tag/v0.1.0) (`3ab2a76`). APK SHA-256 `e0f5556a…199f` (full digest in `stuntloc-v0.2.0.apk.sha256`), certificate SHA-256 `F6:7C:D0:D8…62:3C`; R8 mapping attached. A lost keystore means no in-place upgrades.
- **Maintenance**: Refresh this index after material merges or new verification; confirm live main/checks before relying on this snapshot. Keep original evidence in L3, never duplicate entire specs.

## L2 On-Demand Rules & Skills
- `.agents/rules/10-mock-service-contracts.md` (`glob`: `mock/`, `session/`, `ring/`, `MainActivity.kt`)
- `.agents/rules/20-gpx-geo-data.md` (`glob`: `route/`, `geo/`, `io/`, `data/`, `Home*`/`*Panel`/`RouteDraftStore`/`SearchPage`/`MapLayers`/`SettingsScreen`/`StuntApp` UI)
- `.agents/rules/30-build-verify-lessons.md` (`model_decision`: Gradle/CI/Lint/testing pitfalls)
- `.agents/skills/stuntloc-device-verify/SKILL.md` (on-demand adb device runbook; host specifics in untracked `local/HOST.md`)

## L3 Archives (Targeted Reads Only)
- Roadmap & tracking: `docs/reviews/2026-12-03-v3-delivery-roadmap.md`
- Pre-v0.2.0 W6/W7 evidence: `docs/reviews/2026-12-04-w6-w7-evidence-register.md`
- Visual execution baseline: `docs/reviews/2026-12-03-w6-visual-execution-baseline.md`
- Review index: `docs/reviews/README.md`
- Product spec (§6.13 active, with §6.12.1/§6.12.5/§6.12.8; obsolete items listed there): `DESIGN.md`
