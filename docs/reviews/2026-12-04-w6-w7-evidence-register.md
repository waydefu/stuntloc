# W6/W7 — evidence register and release gate

2026-12-04 Asia/Taipei. Updated after #12/#25–28 merged. Track #17–24; all remain open pending required evidence. Implementation merge, CI verification and device acceptance are separate statuses.

## Scope and source baselines

- Verified main snapshot: `712c8af2c33f55ec61c04f4fc5999d919576376e` (#12); [core-test and android-build PASS](https://github.com/waydefu/stuntloc/actions/runs/47168717140), [java-kotlin PASS](https://github.com/waydefu/stuntloc/actions/runs/47168717135). Android unit tests FROM-CACHE on this docs/rules-only head, previous product CI actually executed them. No open PRs at snapshot; all eight Issues #17–24 open.
- #16 merged `237ad6ae`; #25 merged `b5c52b7e` (visual baseline); #26 merged `d5f37ff6` (preflight); #27 merged `f34f7f39` (GPX/map/UI candidate); #28 merged `dd207d17` (CI evidence/security); #12 merged `712c8af2` (memory).
- #27 product [CI](https://github.com/waydefu/stuntloc/actions/runs/47160521486) passed core, Android tests, lint and builds. #28 [CI](https://github.com/waydefu/stuntloc/actions/runs/47161157473), [CodeQL](https://github.com/waydefu/stuntloc/actions/runs/47161157468) and [Dependency Review attempt 2](https://github.com/waydefu/stuntloc/actions/runs/47161157576) passed. The first dependency review failed because the dependency graph was disabled; rerun succeeded after enablement. No claim of full dependency coverage or absence of vulnerabilities.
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
| OPT-17 | #24 | Merged CodeQL java-kotlin manual build and dependency review; runs passed. Confirm extraction and dependency graph completeness; do not equate green workflow with absence of vulnerabilities. |
| OPT-18 | #17/#23 | APK evidence tool groups compressed/uncompressed bytes by ABI, dex, fonts, assets and resources. No blind stripping. |
| OPT-19 | #24 | APK SHA-256 and exact checkout commit recorded in CI evidence. Release version/signing/provenance still needs maintainer approval; no release. |
| OPT-20 | #24 | Baseline sampled CI Gradle wall times: docs-only #25 core 18 s / Android 25 s (app unit test FROM-CACHE); #26 latest core 33 s / Android 3m53s. These are build times, not runner billing. Retain existing gates and cancellation; cost sample too small for skipping required builds. |

## Latest build evidence (verified snapshot)

[CI artifact report](https://github.com/waydefu/stuntloc/actions/runs/47168717140) (`android-ci-evidence`, artifact 15756497751) reports:

| APK | Bytes | SHA-256 |
|---|---:|---|
| Debug | 83,005,138 | `54d1c80835c5cb3d293025f2018385eac4bf3a1a49c4a73bf8d6490d09a62526` |
| Release (unsigned) | 45,704,133 | `d3ed9bcecb094005e35e7816e5b7f8a6aae9304da6441955af007e83a3e16d20` |
| Instrumentation test | 2,472,722 | `dd65ba173159dfcb4aea0b53efbd68d5752ee60b1ba7ff576c2cbd25d0a7893e` |

The uploaded artifact contains evidence reports, not installable APKs. These are build outputs, not a release or a device performance baseline.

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
