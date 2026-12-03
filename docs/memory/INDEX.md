# StuntLoc Memory Index (L1)

> Read on task start before opening L3 archives. Do not duplicate full specs here.

## Current Baseline (2026-12-03)
- **Merged**: `PR #1` (`STL-01..40` reviews), `PR #2` (V3 slices 1–4, `STL-01..12/22/37/39`, CI), `PR #3–5` (U16/U17 specs & roadmap), `PR #6` W0 (JDK 21, `:app` unit test + release CI), `PR #7` W1 (core JVM doubles/tests), `PR #8` W3 (`STL-23..30`), `PR #9` W2 (`STL-13..21`), `PR #10` (status sync), `PR #11` W3.5 (DataStore `retryWhen` + corruption handler, onboarding write error, API 31/32 cancellable `Geocoder`, single-slot `RoutePayloadStore`, URL path/exception redaction, cross-module failure cleanup).
- **Coverage vs Device**: 34/40 `STL` items covered (`STL-31..36` belong to W4). `W4–W7` are `PLANNED` (not started).
- **Device `NOT_RUN`**: API 31/32 real import/download/blocking Geocoder, live `appops`/`POST_NOTIFICATIONS` revocation, 100k-point GPX UI smoothness, offline style retry & DataStore corruption on device.

## L2 On-Demand Rules & Skills
- `.agents/rules/10-mock-service-contracts.md` (`glob`: `mock/`, `session/`, `ring/`, `MainActivity.kt`)
- `.agents/rules/20-gpx-geo-data.md` (`glob`: `route/`, `geo/`, `io/`, `data/`, route/scenario/picker/settings/home UI)
- `.agents/rules/30-build-verify-lessons.md` (`model_decision`: Gradle/CI/Lint/testing pitfalls)
- `.agents/skills/stuntloc-device-verify/SKILL.md` (on-demand POCO F8 Ultra ADB runbook)

## L3 Archives (Targeted Reads Only)
- Roadmap & tracking: `docs/reviews/2026-12-03-v3-delivery-roadmap.md`
- Review index: `docs/reviews/README.md`
- Product spec (§6.11 active, §6.11.5 obsolete): `DESIGN.md`
