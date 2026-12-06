---
trigger: model_decision
description: "When building, running Gradle/CI/Lint, triaging Maven 429 or build errors, or designing unit vs on-device verification in StuntLoc."
---
# Build, CI, Lint & Testing Lessons (L2)

## Build & CI Root Causes (Keep Fixes, Drop Raw Logs)
- **Host Android build**: Stock Maven `aapt2` is x86-64. On aarch64 hosts pass a native `aapt2` 2.20+ to `tools/build-apk.sh` via `STUNTLOC_AAPT2`; Debian `aapt2` 2.19 fails on `compileSdk 37.2`. Follow `local/HOST.md` when it exists.
- **Android Lint `MissingPermission`**: Lint does not treat Kotlin `runCatching` as an explicit `SecurityException` handler. Keep explicit `try { ... } catch (e: SecurityException)` at `LocationManager.getLastKnownLocation` and `NotificationManagerCompat.notify` call sites.
- **Gradle 9 JUnit Platform**: Both `:core` and `:app` need `testRuntimeOnly(libs.junit.platform.launcher)` and `useJUnitPlatform()`. `:app` uses `unitTests.isReturnDefaultValues = true` to run pure-JVM tests without Robolectric.
- **Constructor JVM clash**: Two constructors taking `Flow<Preferences>` vs `Flow<Settings>` collide after type erasure; keep one primary constructor and derive the mapped Flow as a property.
- **CI Maven Central 429**: Transient `429 Too Many Requests` on runner dependency resolution is an upstream rate-limit, not a code bug—rerun failed jobs once rather than changing build files.

## Testing Blind Spots to Prevent
- Do not write false-positive negative tests: e.g., DOCTYPE rejection fixtures must contain valid `<trkseg><trkpt>` and assert `"DOCTYPE"` in the failure message so the test fails if the guard breaks.
- Blocking-API timeout tests must use a real blocking primitive (`CountDownLatch`), not just cancellable `delay()`.
- Flow recovery tests must collect multiple emissions across `IOException` + subsequent write, not just `.first()`.
- Keep product code fixes and `.agents/` memory/rule updates in separate PRs.
