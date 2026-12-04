# StuntLoc Memory Index (L1)

> Read on task start before opening L3 archives. Do not duplicate full specs here.

## Current Baseline (2026-12-04, Round 2)
- **Verified main snapshot**: `42453d8f`; [CI](https://github.com/waydefu/stuntloc/actions/runs/47250547627) PASS; [CodeQL](https://github.com/waydefu/stuntloc/actions/runs/47250547702) PASS (`56/56` main Kotlin files scanned, 76 rules, 0 alerts). Issues #17–24 remain open.
- **Open reviewable PRs (unmerged)**:
  - **PR #30** (`feat/w6-bench-tests-hardening`, `b60843e`, CI/CodeQL/DepReview PASS): single-pass GPX DOCTYPE scan & `StringBuilder` reuse (JVM 165k-pt p50 `339.6ms` DOM -> `149.9ms` SAX, peak heap `-73%`), 4 new Compose/Android SAX `androidTest` suites, `libs.versions.toml` test catalog, Manifest `usesCleartextTraffic=false` & API 31+ `dataExtractionRules`, CI `validate-wrappers`, `tools/device-evidence.sh`.
  - **PR #31** (`feat/w6-console-craft-and-perf`, `51e005c`, stacked on #30): Z0–Z5 industrial console craft (`RingHousing` API 33+ AGSL + API 31/32 fallback, recessed aperture shadow, `Band`, `MenuTiles`, `ReadoutTile`, `Cables`), cross-page UX/a11y/`>=48dp` touch targets, recomposition/overlay-pause/`Reveal`/`Motion`/`MapStyleLoader` fixes (`:core:test` 118/118, `:app:testDebugUnitTest` 98/98, `:app:lintDebug` PASS).
- **Merged implementation**: W0–W3.5 (#6–11), W4 (#13), W5 (#14–16), #12 memory, #25–29 W6/W7 baseline & candidates; all 40/40 original STL IDs have merged repair coverage, not full device acceptance.
- **Current focus**: W6 PARTIAL, W7 PARTIAL. Follow [evidence register](../reviews/2026-12-04-w6-w7-evidence-register.md) for OPT-01–20, #17–24 and VQ01–08.
- **Device NOT_RUN on latest candidate**: POCO F8 Ultra currently holds older `2026-12-03` APK (`9aa801c0...`); installing new candidate APKs (`app-debug.apk` `4ade5a39...`, `app-debug-androidTest.apk` `c9376726...`) requires explicit user `adb install` before running `am instrument`, `tools/device-evidence.sh` (startup/gfxinfo/meminfo/thermal/screencap), VQ01–08 visual review, API 31/32 compatibility, and release signing.
- **Maintenance**: Refresh this index after material merges or new verification; confirm live main/checks before relying on this snapshot. Keep original evidence in L3, never duplicate entire specs.

## L2 On-Demand Rules & Skills
- `.agents/rules/10-mock-service-contracts.md` (`glob`: `mock/`, `session/`, `ring/`, `MainActivity.kt`)
- `.agents/rules/20-gpx-geo-data.md` (`glob`: `route/`, `geo/`, `io/`, `data/`, route/scenario/picker/settings/home UI)
- `.agents/rules/30-build-verify-lessons.md` (`model_decision`: Gradle/CI/Lint/testing pitfalls)
- `.agents/skills/stuntloc-device-verify/SKILL.md` (on-demand POCO F8 Ultra ADB runbook)

## L3 Archives (Targeted Reads Only)
- Roadmap & tracking: `docs/reviews/2026-12-03-v3-delivery-roadmap.md`
- Current W6/W7 evidence: `docs/reviews/2026-12-04-w6-w7-evidence-register.md`
- Visual execution baseline: `docs/reviews/2026-12-03-w6-visual-execution-baseline.md`
- Review index: `docs/reviews/README.md`
- Product spec (§6.11 active, §6.11.5 obsolete): `DESIGN.md`
