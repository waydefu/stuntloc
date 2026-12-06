# StuntLoc Memory Index (L1)

> Read on task start before opening L3 archives. Do not duplicate full specs here.

## Current Baseline (2026-12-06)
- **Main**: W6 (#30, #31) with its evidence sync (#32), W7 v4 neon thumb-arc (#33), host-neutral docs (#34), optional release signing (#35) and auto-opening gates plus the `ACCESS_MOCK_LOCATION` picker fix (#36) are merged. Issues #17–24 remain open. Confirm live main/checks before relying on this snapshot.
- **Merged implementation**: W0–W3.5 (#6–11), W4 (#13), W5 (#14–16), #12 memory, #25–29 W6/W7 baseline & candidates, #30–36; all 40/40 original STL IDs have merged repair coverage, not full device acceptance.
- **Current spec**: `DESIGN.md` §6.12 (neon amber, thumb-arc home, glow 標準/低); its obsolete list overrides §6.11.
- **Device evidence**:
  - W6 candidate `51e005c` on the high-end test device (2026-12-04; Android 16 SDK 36, `1200×2608` 480dpi 120Hz, `font_scale=1.25`): connected androidTest 15/16 PASS (the failure was a test-coordinate overlap, fixed in #30), cold start median 336 ms, idle PSS 275–281 MB, mock start/stop clean. Full numbers in the [evidence register](../reviews/2026-12-04-w6-w7-evidence-register.md).
  - W7 (#33): home idle/running and the route page DEVICE_VERIFIED by screenshots; the launcher icon was confirmed by the maintainer on the device.
  - Signed R8 release `3ab2a76` (2026-12-06): permission dialogs, auto-open of Developer options, picker selection then automatic push, `gps`/`network` `[mock]` with probe Verified, foreground service and notification, full cleanup after Stop: DEVICE_VERIFIED.
- **Remaining device NOT_RUN**: connected androidTest on the W7 build; W7 sub-page/compact/TalkBack screenshots; glow 低 outdoor legibility; HyperOS honouring the mock-location row highlight; API 31/32 device; release (R8) profiling and 30-min endurance.
- **Release**: [v0.1.0 pre-release](https://github.com/waydefu/stuntloc/releases/tag/v0.1.0) published 2026-12-06 from `3ab2a76`, signed with the maintainer's local keystore (#35). APK SHA-256 `2c3ec24e…1dfc`, certificate SHA-256 `F6:7C:D0:D8…62:3C`; full values in the release notes. A lost keystore means no in-place upgrades.
- **Maintenance**: Refresh this index after material merges or new verification; confirm live main/checks before relying on this snapshot. Keep original evidence in L3, never duplicate entire specs.

## L2 On-Demand Rules & Skills
- `.agents/rules/10-mock-service-contracts.md` (`glob`: `mock/`, `session/`, `ring/`, `MainActivity.kt`)
- `.agents/rules/20-gpx-geo-data.md` (`glob`: `route/`, `geo/`, `io/`, `data/`, route/scenario/picker/settings/home UI)
- `.agents/rules/30-build-verify-lessons.md` (`model_decision`: Gradle/CI/Lint/testing pitfalls)
- `.agents/skills/stuntloc-device-verify/SKILL.md` (on-demand adb device runbook; host specifics in untracked `local/HOST.md`)

## L3 Archives (Targeted Reads Only)
- Roadmap & tracking: `docs/reviews/2026-12-03-v3-delivery-roadmap.md`
- Current W6/W7 evidence: `docs/reviews/2026-12-04-w6-w7-evidence-register.md`
- Visual execution baseline: `docs/reviews/2026-12-03-w6-visual-execution-baseline.md`
- Review index: `docs/reviews/README.md`
- Product spec (§6.12 active; obsolete items listed there): `DESIGN.md`
