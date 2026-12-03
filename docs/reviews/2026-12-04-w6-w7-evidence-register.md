# W6/W7 — evidence register and release gate

2026-12-04 Asia/Taipei. Track #17–24. All rows remain open until exact-head review and the required evidence exist. PR #26 is green at c8135cc5; PR #27 is a candidate stacked on #26. This document and CI evidence tooling are independent of the product stack.

## Scope and source baselines

- Main: 237ad6aeb444e2212da39783f2cd7b47522f3385 (merged #16, core and Android CI green).
- #25: bace2371985576f349fc132f084d91aedadcb245, documentation-only, green, not merged.
- #26: c8135cc53f1891436715e5bd4d004b687e823a3b, green, not merged; final review and actual UI validation pending.
- #27 initial head: ecc23c3d6d0c9e81288b904c1261ce66bdba201e, product candidate. Follow current head, not this snapshot alone.
- Original user-approved reference was available locally and inspected for multilayer casing, directional reflected light, environment depth and metal module plates. No reference bitmap was committed. No fabricated telemetry or location imagery is accepted.

## Optimization register

| ID | Work package | Candidate implementation / remaining evidence |
|---|---|---|
| OPT-01 | #19 | #27 remembers serialization by route and marker data. Measure main-thread cost and native source updates. |
| OPT-02 | #22 | #27 SAX event reader retains bounded byte snapshot. Compare baseline DOM vs candidate on identical JVM/Android fixture and device peak memory. |
| OPT-03 | #22 | #27 direct hierarchy, DTD/external entity defense, file-wide budgets and negative tests. Android provider/API compatibility pending. |
| OPT-04 | #22 | #26 uses point count directly for count-only checks. Audit allocations with profiling, no unverified global allocation claim. |
| OPT-05 | #19 | #27 bounded network workers and 35 s logical deadline. Actual offline/stalled network behavior pending. |
| OPT-06 | #19 | #27 30 min cache lifetime, explicit invalidation and cancellation guard. Validate delayed fetch/retry and network recovery. |
| OPT-07 | #19 | Full-screen map mask still exists. Measure overdraw/frame time before choosing a renderer or aperture architecture. NOT_RUN. |
| OPT-08 | #19 | Two remembered map states remain. Measure native allocation and navigation before changing retention. NOT_RUN. |
| OPT-09 | #21 | #27 fixed tick geometry cached and housing separated. Frame trace pending. |
| OPT-10 | #21 | Cache expensive calculations; isolate draw reads. Full recomposition trace pending, not a claim that all unnecessary recompositions were removed. |
| OPT-11 | #21 | Existing lifecycle-aware animation/tickers retained. Measure duplicated collectors/tickers before redesign. NOT_RUN. |
| OPT-12 | #21 | Existing transition layer retained. GPU compositing trace and reduced-motion checks pending. |
| OPT-13 | #19 | #27 general POI labels retained; verify native names, landmarks, attribution, glyph cost and readability at multiple zooms. |
| OPT-14 | #23 | Configure Compose instrumentation and initial narrow control test; compile instrumentation APK in CI. Additional behavior tests and connected execution pending. |
| OPT-15 | #17/#23 | Device evidence matrix below; no measured startup/frame/PSS baseline yet. |
| OPT-16 | #21 | #27 extracts RingHousing; #26 extracts BoundedBlocking and SettingsWriter. Larger structural changes only with an explicit ownership/test benefit. |
| OPT-17 | #24 | Candidate CodeQL java-kotlin manual build plus dependency review. Confirm CodeQL actually extracts Kotlin; dependency graph coverage and action permissions unverified. |
| OPT-18 | #17/#23 | APK evidence tool groups compressed/uncompressed bytes by ABI, dex, fonts, assets and resources. No blind stripping. |
| OPT-19 | #24 | APK SHA-256 and exact checkout commit recorded in CI evidence. Release version/signing/provenance still needs maintainer approval; no release. |
| OPT-20 | #24 | Baseline sampled CI Gradle wall times: docs-only #25 core 18 s / Android 25 s (app unit test FROM-CACHE); #26 latest core 33 s / Android 3m53s. These are build times, not runner billing. Retain existing gates and cancellation; cost sample too small for skipping required builds. |

## Device acceptance (NOT_RUN)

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
