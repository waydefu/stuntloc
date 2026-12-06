# StuntLoc Memory Index (L1)

> Read on task start before opening L3 archives. Do not duplicate full specs here.

## Current Baseline (2026-12-04, Round 2)
- **Verified main snapshot**: `42453d8f`; [CI](https://github.com/waydefu/stuntloc/actions/runs/47250547627) PASS; [CodeQL](https://github.com/waydefu/stuntloc/actions/runs/47250547702) PASS (`56/56` main Kotlin files scanned, 76 rules, 0 alerts). Issues #17–24 remain open.
- **Open reviewable PRs (unmerged)**:
  - **PR #30** (`feat/w6-bench-tests-hardening`, `b60843e`, CI/CodeQL/DepReview PASS): single-pass GPX DOCTYPE scan & `StringBuilder` reuse (JVM 165k-pt p50 `339.6ms` DOM -> `149.9ms` SAX, peak heap `-73%`), 4 new Compose/Android SAX `androidTest` suites, `libs.versions.toml` test catalog, Manifest `usesCleartextTraffic=false` & API 31+ `dataExtractionRules`, CI `validate-wrappers`, `tools/device-evidence.sh`.
  - **PR #31** (`feat/w6-console-craft-and-perf`, `51e005c`, stacked on #30): Z0–Z5 industrial console craft (`RingHousing` API 33+ AGSL + API 31/32 fallback, recessed aperture shadow, `Band`, `MenuTiles`, `ReadoutTile`, `Cables`), cross-page UX/a11y/`>=48dp` touch targets, recomposition/overlay-pause/`Reveal`/`Motion`/`MapStyleLoader` fixes (`:core:test` 118/118, `:app:testDebugUnitTest` 98/98, `:app:lintDebug` PASS).
- **Merged implementation**: W0–W3.5 (#6–11), W4 (#13), W5 (#14–16), #12 memory, #25–29 W6/W7 baseline & candidates; all 40/40 original STL IDs have merged repair coverage, not full device acceptance.
- **Current focus**: W6 PARTIAL, W7 PARTIAL. Follow [evidence register](../reviews/2026-12-04-w6-w7-evidence-register.md) for OPT-01–20, #17–24 and VQ01–08.
- **POCO F8 Ultra on-device evidence (2026-12-04, Debug APK `4ade5a39...` / `51e005c`, Android 16 SDK 36, `1200×2608` 480dpi 120Hz `font_scale=1.25`)**:
  - Connected `am instrument`: **15/16 PASS** (`GpxParserAndroidRuntimeTest` 4/4 incl. real Android `ExpatReader` 100k pts 5.70 MB in **1,587 ms**; `OnboardingAndAboutTest` 4/4; `ResponsiveAndAccessibilityTest` 3/3; `ConsoleSmokeTest` 1/1; 1 failure was test coordinate overlap hitting `about_close_button`, fixed in #30 follow-up commit).
  - Startup (N=5): Cold `median 336.0 ms` (315–356), Hot `median 72.0 ms` (65–73). Memory: Idle PSS `275–281 MB` (RSS `423–431 MB`, Graphics `44–57 MB`), Running 5s PSS `297.6 MB` (`Graphics 63.9 MB`). Frame timing (Skia Vulkan, Debug): Idle `p50 10ms / p95 150ms / p99 300ms` (GPU `p50 5ms / p99 12ms`), Running 5s `p50 14ms / p95 77ms / p99 200ms` (jank `6.18%`). `MapStyleLoader` live log: `111 -> 102 layers, 20 labels native-only, 8 sprite/pattern dropped, 102 recoloured` (POIs retained). Mock start/stop: `gps`/`network [mock]`, `isForeground=true types=0x8`, `probe at push 0: Verified`, stop leaves `0` `[mock]` providers. Battery 5%→4% (40.2→40.4°C, `Thermal Status: 0`).
- **Remaining device NOT_RUN**: Re-run updated 17-test `androidTest` APK; HomeScreen/subpage manual screenshots after dismissing `AboutOverlay` (VQ01–07 visual sign-off, 2 ABOUT draws, multi-zoom POI/OSM readability, TalkBack, `ANIMATOR_DURATION_SCALE=0`); API 31/32 device; Release (R8) profiling & 30-min endurance; release signing/publication.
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
