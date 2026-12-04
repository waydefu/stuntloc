# W6/W7 — evidence register and release gate

2026-12-04 Asia/Taipei. Updated after #12/#25–28 merged. Track #17–24; all remain open pending required evidence. Implementation merge, CI verification and device acceptance are separate statuses.

## Scope and source baselines

- Verified main snapshot: `42453d8f4701164fca25919c2f92468fbf405eaf` (#29); [CI PASS](https://github.com/waydefu/stuntloc/actions/runs/47250547627), [CodeQL PASS](https://github.com/waydefu/stuntloc/actions/runs/47250547702) (`56 out of 88` Kotlin files scanned = **56/56 main Kotlin source files**, 76 rules, 0 alerts). Issues #17–24 remain open.
- Open reviewable candidate PRs (unmerged):
  - **PR #30** (`feat/w6-bench-tests-hardening`, `b60843e`): GPX single-pass pre-scan + `StringBuilder` reuse, 4 new Compose/Android SAX `androidTest` suites, `libs.versions.toml` test catalog, Manifest `usesCleartextTraffic=false` + API 31+ `dataExtractionRules`, CI `validate-wrappers`, `tools/device-evidence.sh`. GitHub checks (`core-test`, `android-build`, `CodeQL`, `java-kotlin`, `dependency-review`) all **PASS**.
  - **PR #31** (`feat/w6-console-craft-and-perf`, `51e005c`, stacked on #30): Z0–Z5 high-craft industrial console (`RingHousing` API 33+ AGSL + API 31/32 fallback, recessed aperture shadow, `Band`/`MenuTiles`/`ReadoutTile`/`Cables`), cross-page UX/a11y/`>=48dp` touch targets, recomposition/overlay-pause/`Reveal`/`Motion`/`MapStyleLoader` per-URL invalidation. Local `:core:test` 118/118, `:app:testDebugUnitTest` 98/98, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, `:app:assembleRelease` (`lintVitalRelease` + R8) **PASS**.
- #16 merged `237ad6ae`; #25 merged `b5c52b7e` (visual baseline); #26 merged `d5f37ff6` (preflight); #27 merged `f34f7f39` (GPX/map/UI candidate); #28 merged `dd207d17` (CI evidence/security); #12 merged `712c8af2` (memory); #29 merged `42453d8f` (docs sync).
- Original user-approved reference was available locally and inspected for multilayer casing, directional reflected light, environment depth and metal module plates. No reference bitmap was committed. No fabricated telemetry or location imagery is accepted.

## Optimization register

| ID | Work package | Candidate implementation / remaining evidence |
|---|---|---|
| OPT-01 | #19 | #27 remembers serialization by route and marker data. Measure main-thread cost and native source updates on device. |
| OPT-02 | #22 | **JVM VERIFIED (#30)** on OpenJDK 21.0.12 `-Xmx512m` (see DOM vs SAX table below): single-pass `containsDoctype` + `StringBuilder` reuse cuts 165k-pt p50 `339.6ms` DOM -> `149.9ms` SAX (`2.27x`), alloc `-56%`, peak heap `-73%`, exact equality `DOM == SAX`. Android Expat runtime test added (`GpxParserAndroidRuntimeTest`), connected device run pending install. |
| OPT-03 | #22 | #27 direct hierarchy, DTD/external entity defense, file-wide budgets and negative tests; #30 adds mixed-case/UTF-8/16/32 tests + Android Expat `androidTest`. Connected API 31–36 run pending install. |
| OPT-04 | #22 | #26 uses `points.size` directly for count-only checks; #30 eliminates per-`<ele>` `StringBuilder` allocations. Device allocation profiling pending. |
| OPT-05 | #19 | #27 bounded network workers and 35 s logical deadline. Actual offline/stalled network behavior pending on device. |
| OPT-06 | #19 | #27 30 min cache lifetime; **#31** scopes `invalidateCache(url)` to per-URL epochs (unit tested). Delayed fetch/network recovery pending on device. |
| OPT-07 | #19 | Full-screen map mask intentionally retained pending on-device `gfxinfo`/overdraw trace. NOT_RUN. |
| OPT-08 | #19 | Two remembered map states intentionally retained pending on-device `meminfo`/navigation trace. NOT_RUN. |
| OPT-09 | #21 | #27 fixed tick geometry cached and housing separated; **#31** adds cached API 33+ AGSL bezel + API 31/32 fallback and removes clashing `3dp` white outer arcs. Frame trace pending. |
| OPT-10 | #21 | **#31** fixes per-second `derivedStateOf` recreation (`remember(startedAtElapsedMs, lastPushElapsedMs)`) in `HomeScreen`/`TopStrip`/`ConsoleBars` and removes per-second `LaunchedEffect(mapState, point)` restart. Full device recomposition trace pending. |
| OPT-11 | #21 | **#31** pauses hidden `HomeScreen`/`PickerScreen`/`TopStrip` animations & monotonic tickers while full-screen overlays cover them (`animationsActive = !anyOverlayOpen`), and adds live `ANIMATOR_DURATION_SCALE` `ContentObserver` in `Motion.kt`. Device trace pending. |
| OPT-12 | #21 | **#31** drops lingering `graphicsLayer` + `clipRect` in `Reveal.kt` once settled. GPU compositing trace and reduced-motion video pending on device. |
| OPT-13 | #19 | #27 retains general POI layers (`poi_r1`/`poi_r7`/`poi_r20`); **#31** adds unit test for `shouldKeepLayer` POI retention. Device glyph cost & readability at multiple zooms pending. |
| OPT-14 | #23 | **#30** expands `androidTest` with 4 suites (`ConsoleNavigationAndStopTest`, `OnboardingAndAboutTest`, `ResponsiveAndAccessibilityTest`, `GpxParserAndroidRuntimeTest`) and unifies AndroidX test deps in `libs.versions.toml`. Connected `am instrument` run pending user APK install. |
| OPT-15 | #17/#23 | **#30** adds read-only `tools/device-evidence.sh` (startup/meminfo/gfxinfo/thermal/screencap/instrument). Device run blocked on user `adb install` of updated APK (device currently holds 2026-12-03 `9aa801c0...`). |
| OPT-16 | #21 | #27 extracts `RingHousing`; #26 extracts `BoundedBlocking` and `SettingsWriter`; #31 isolates `@RequiresApi(33)` `RingHousingShaderHelper`. Larger structural changes only with explicit ownership/test benefit. |
| OPT-17 | #24 | **Verified on `42453d8`**: CodeQL job `144764855280` scanned `56/56` main Kotlin files (76 rules, 0 alerts). #30 adds Manifest `usesCleartextTraffic=false`, API 31+ `dataExtractionRules`, and CI `validate-wrappers: true`. Dependency Review passes on PR #30 (`fail-on-severity: high`; license check & gradle dependency submission remain future governance decisions). |
| OPT-18 | #17/#23 | `tools/apk-evidence.py` reports compressed/uncompressed groups and SHA-256; #31 adds only `+33,808` bytes (`+0.07%`) to unsigned Release APK. |
| OPT-19 | #24 | APK SHA-256 and exact commit recorded for `42453d8` and candidate #31. Release version/signing/provenance requires maintainer approval; no release. |
| OPT-20 | #24 | Baseline sampled CI Gradle wall times: docs-only #25 core 18 s / Android 25 s; #26 latest core 33 s / Android 3m53s. Retain existing gates and cancellation; do not skip required product builds. |

## JVM GPX Benchmark Evidence (OPT-02 / #22, 2026-12-04)

Measured on ARM64 host, OpenJDK `21.0.12`, `-Xms512m -Xmx512m`, 3 warmups + 10 runs (`bytes`) / 5 runs (`stream`). Exact semantic equality (`DOM == SAX: true`) confirmed across all three fixtures.

| Fixture | Size | Parser | `containsDoctype` p50 | Parse p50 | Alloc p50 | Peak Heap Δ p95 |
|---|---:|---|---:|---:|---:|---:|
| `100k_single` (100k pts) | 6.11 MiB | DOM (`d5f37ff6`) | — | 171.2 ms | 108.4 MiB | 107.0 MiB |
| `100k_single` (100k pts) | 6.11 MiB | SAX (`42453d8`) | 58.6 ms | 164.8 ms | 53.3 MiB | 53.0 MiB |
| `100k_single` (100k pts) | 6.11 MiB | **SAX (#30)** | **3.3 ms** | **100.7 ms (1.70x)** | **47.9 MiB (-56%)** | **47.0 MiB (-56%)** |
| `100k_multiseg` (500×200+10rte) | 6.17 MiB | DOM (`d5f37ff6`) | — | 198.9 ms | 110.3 MiB | 110.0 MiB |
| `100k_multiseg` (500×200+10rte) | 6.17 MiB | SAX (`42453d8`) | 72.8 ms | 198.1 ms | 54.0 MiB | 54.0 MiB |
| `100k_multiseg` (500×200+10rte) | 6.17 MiB | **SAX (#30)** | **3.8 ms** | **106.2 ms (1.87x)** | **48.6 MiB (-56%)** | **48.0 MiB (-56%)** |
| `165k_near_cap` (165k pts) | 10.07 MiB | DOM (`d5f37ff6`) | — | 339.6 ms | 180.7 MiB | 294.5 MiB |
| `165k_near_cap` (165k pts) | 10.07 MiB | SAX (`42453d8`) | 87.7 ms | 252.0 ms | 88.4 MiB | 89.0 MiB |
| `165k_near_cap` (165k pts) | 10.07 MiB | **SAX (#30)** | **9.9 ms** | **149.9 ms (2.27x)** | **79.6 MiB (-56%)** | **80.0 MiB (-73%)** |

## Latest build evidence

**Main baseline (`42453d8` / `712c8af2`)** — [CI artifact report](https://github.com/waydefu/stuntloc/actions/runs/47168717140):

| APK | Bytes | SHA-256 |
|---|---:|---|
| Debug | 83,005,138 | `54d1c80835c5cb3d293025f2018385eac4bf3a1a49c4a73bf8d6490d09a62526` |
| Release (unsigned) | 45,704,133 | `d3ed9bcecb094005e35e7816e5b7f8a6aae9304da6441955af007e83a3e16d20` |
| Instrumentation test | 2,472,722 | `dd65ba173159dfcb4aea0b53efbd68d5752ee60b1ba7ff576c2cbd25d0a7893e` |

**Combined W6 candidate (`PR #31`, `51e005c`, includes `PR #30`)** — local `tools/apk-evidence.py`:

| APK | Bytes | Delta vs `42453d8` | SHA-256 |
|---|---:|---:|---|
| Debug | 83,137,309 | +132,171 (+0.16%) | `4ade5a3980d6e857d31d444c4be9981a66a3ace84e4a337f535ae84a144e780e` |
| Release (unsigned) | 45,737,941 | +33,808 (+0.07%) | `eb3cb4ade7772eafce7567bc18001714f59baed71dd90de2f6275b2adc593983` |
| Instrumentation test | 2,607,164 | +134,442 (+5.44%) | `c93767266ec96384d77d849988aeb993c3c6b51417b3a5eda46a8edcd4f737df` |

The uploaded CI artifact contains evidence reports, not installable APKs. These are build outputs, not a release or a device performance baseline.

## POCO F8 Ultra on-device evidence (2026-12-04, Debug candidate `51e005c`)

- **Device & environment**: Xiaomi POCO F8 Ultra (`25102PCBEG`, `myron`), Android 16 (SDK 36, `OS3.0.303.0.WPMTWXM`), `1200×2608` @ `480 dpi` (`400×869 dp`), `120 Hz` (Skia Vulkan), `font_scale = 1.25`, `animator_duration_scale = 1.0`, dark theme, Debug variant.
- **Installed APKs verified via `sha256sum`**:
  - `dev.stuntloc`: `4ade5a3980d6e857d31d444c4be9981a66a3ace84e4a337f535ae84a144e780e` (`PR #31`, `51e005c`)
  - `dev.stuntloc.test`: `c93767266ec96384d77d849988aeb993c3c6b51417b3a5eda46a8edcd4f737df`
- **Connected Instrumentation (`am instrument -w`, 16 tests, 22.124 s)**: **15/16 PASS**
  - `GpxParserAndroidRuntimeTest`: **4/4 PASS** — real Android `ExpatReader` SAX runtime passed GPX 1.0/1.1, prefix, no-ns, `<extensions>`, multi-`<trkseg>`, mixed `<trk>`/`<rte>`, non-finite `<ele>`, UTF-8/16LE/32LE DOCTYPE rejection, `MAX_DEPTH`, and parsed **100,000 synthetic points (5,701,221 bytes) in 1,587 ms**.
  - `OnboardingAndAboutTest`: **4/4 PASS** (real `AssetManager` `LICENSE-Apache-2.0.txt` & `OFL-*.txt` expansion, natural 7-pool `L→A→B→C→D→E→F` ABOUT with zero leaked internal IDs across 2 seeds, recomposition stability, `Running` suppression).
  - `ResponsiveAndAccessibilityTest`: **3/3 PASS** (`360dp × 520dp`, `fontScale = 2.0f`).
  - `ConsoleSmokeTest`: **1/1 PASS**.
  - `ConsoleNavigationAndStopTest`: **3/4 PASS**; 1 failure (`aboutOverlayBlocksTouchPassThroughAndHidesUnderlyingAccessibility`) was caused by `tile_route`'s bottom-of-screen coordinates overlapping `AboutOverlay`'s `about_close_button` on `1200×2608` (touch legitimately closed the overlay, not pass-through). Fixed in #30 follow-up commit (split into deterministic 17 tests; rerun on updated test APK is `NOT_RUN`).
- **Startup, Memory, Frame Timing & Thermal (`tools/device-evidence.sh`, Debug APK — not a Release benchmark)**:
  - **Cold start** (`am force-stop` + `am start -W`, N=5): `min = 315 ms`, **`median = 336.0 ms`**, `max = 356 ms`, `mean = 334.0 ms` (`WaitTime median = 338.0 ms`).
  - **Hot/Warm start** (`MAIN/HOME` intent + `am start -W`, N=5): `min = 65 ms`, **`median = 72.0 ms`**, `max = 73 ms`, `mean = 70.6 ms` (`WaitTime median = 74.0 ms`). Note: HyperOS blocks `input keyevent KEYCODE_HOME` (`INJECT_EVENTS SecurityException`); `tools/device-evidence.sh` updated to use `HOME` intent.
  - **Memory (`dumpsys meminfo`)**:
    - Post-cold idle: `TOTAL PSS = 281,140 KB` (~274.6 MiB), `TOTAL RSS = 430,820 KB`, `Native Heap = 100.7 MB`, `Dalvik Heap = 18.0 MB`, `Graphics = 57.2 MB` (`EGL mtrack = 48.5 MB`, `GL mtrack = 1.0 MB`).
    - Post-warm idle: `TOTAL PSS = 275,050 KB` (~268.6 MiB), `TOTAL RSS = 422,648 KB`, `Graphics = 44.3 MB`.
    - Active mock run (5 s): `TOTAL PSS = 297,623 KB` (~290.6 MiB), `TOTAL RSS = 442,180 KB`, `Graphics = 63.9 MB`.
  - **Frame timing (`dumpsys gfxinfo framestats`, Skia Vulkan, 120 Hz)**:
    - Idle + cold/warm launch window (146 frames): `p50 = 10 ms`, `p90 = 113 ms`, `p95 = 150 ms`, `p99 = 300 ms`, `Janky frames = 22 (15.07%)`; **GPU**: `p50 = 5 ms`, `p90 = 8 ms`, `p95 = 9 ms`, `p99 = 12 ms`, `Total GPU memory = 15.06 MB`, `Glyph Cache = 1.12 MB (67 glyphs)`, `Slow bitmap uploads = 0`.
    - Active mock run 5 s (502 frames): `p50 = 14 ms`, `p90 = 44 ms`, `p95 = 77 ms`, `p99 = 200 ms`, `Janky frames = 31 (6.18%)`, `Slow UI thread = 30`, `Slow issue draw commands = 24`.
  - **Map style & Mock service live verification**:
    - `MapStyleLoader` live log: `style rewritten: 111 -> 102 layers, 20 labels native-only, 8 sprite/pattern layers dropped, 102 recoloured` (confirms general POI retention on live map style).
    - `--es debug start` → `gps provider [mock]`, `network provider [mock]`, `isForeground=true types=0x8`, `probe at push 0: Verified`, 1 s push loop (3–4 ms/push). `--es debug stop` → `mock_providers_after_stop = 0`.
  - **Thermal & battery**: battery `5% → 4%`, `40.2°C → 40.4°C`, `Thermal Status: 0 (NONE)`, `skin = 45.8°C`.
  - **Screenshots inspected**: `AboutOverlay` (idle & active run with top `ActiveRunStopBanner` `推送中 · 標記正常` + `停止推送` verified visually).

## Remaining device acceptance (NOT_RUN)

Only self-owned/authorized test data and apps; never third-party attendance or mock-indicator evasion. Collect exact APK SHA-256, commit, OS, device, refresh rate, physical screen and dp, font scale, animation scale, theme, build variant. Use public/synthetic test data; redact personal location/credentials.

| Evidence | Method |
|---|---|
| VQ01/02 | Compare same-device home full screenshot and closeups of casing, environment and main control against approved reference. Candidate material is not final acceptance. |
| VQ03 | Verify map road/place/POI/attribution visibility at multiple zoom and crop conditions. |
| VQ04/05 | Four entries, one main action, actual status labels, errors, fixed stop on loading and overlays. |
| VQ06 | Record transitions, rapid navigation and animation scale 0. |
| VQ07 | 360/412/600 dp, landscape, font 2x, TalkBack, both hands, API31/32; ABOUT natural paragraphs without IDs; compare two distinct draws. |
| VQ08 | Macrobenchmark/Perfetto on equivalent build variants, frame duration percentiles and jank, startup, PSS, thermal state, APK composition. |

Use a separate benchmark test target or supported Perfetto capture; no claimed baseline until raw outputs are attached. Record sample count and cold/warm condition. Evaluate DOM/SAX on the existing 100k point fixture and multi-segment fixture, same JDK and heap, with warmups and repeated runs; no runtime speedup claim from code shape alone. Run connected instrumentation with a compatible authorized device; compile-only CI cannot substitute.

## Release boundary

CI checks are retained. Test artifacts are not release artifacts; never upload signing secrets or private location data. Select version and signing strategy before tagging; verify signing certificate and digest independently; publish only with maintainer approval, full safety/device/visual review and rollback plan. Do not add required CodeQL/dependency gates before their jobs and coverage are confirmed. New stable AndroidX Test runner 1.7.0/ext:junit 1.3.0 are test-only; use the pinned Compose BOM, no production dependency bump.

## Official references

- Android Compose UI testing: https://developer.android.com/develop/ui/compose/testing
- AndroidX Test release notes: https://developer.android.com/jetpack/androidx/releases/test
- Android Macrobenchmark: https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview
- Android APK Analyzer: https://developer.android.com/tools/apkanalyzer
- GitHub CodeQL compiled languages: https://docs.github.com/en/code-security/how-tos/find-and-fix-code-vulnerabilities/manage-your-configuration/codeql-for-compiled-languages
- GitHub dependency review: https://docs.github.com/en/code-security/concepts/supply-chain-security/dependency-review
- GitHub workflow artifacts: https://docs.github.com/en/actions/tutorials/store-and-share-data

Decision: no automatic merge, release or closure of #17–24 on the strength of candidate implementation or CI alone.
