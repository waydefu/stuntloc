# StuntLoc Memory Index (L1)

> Read on task start before opening L3 archives. Do not duplicate full specs here.

## Current Baseline (2026-12-04)
- **Verified snapshot**: main `712c8af2`; [CI](https://github.com/waydefu/stuntloc/actions/runs/47168717140) core-test/android-build PASS; [CodeQL](https://github.com/waydefu/stuntloc/actions/runs/47168717135) java-kotlin PASS. No open PRs at snapshot; Issues #17–24 remain open.
- **Merged implementation**: W0–W3.5 (#6–11), W4 (#13), W5 (#14–16); all 40/40 original STL IDs have merged repair coverage, not full device acceptance. #12 adds L0–L3 memory. #25 visual baseline, #26 preflight reliability, #27 SAX/map/UI candidates, #28 instrumentation/APK evidence/security workflows are merged.
- **Current focus**: W6 PARTIAL, W7 PARTIAL. Follow [evidence register](../reviews/2026-12-04-w6-w7-evidence-register.md) for OPT-01–20, #17–24 and VQ01–08. Do not treat the first visual candidate as approved final quality.
- **Device NOT_RUN on latest build**: primary-device visual/interaction regression, API31/32 provider compatibility, permission revocation, 100k GPX memory/time, offline retry/DataStore recovery, TalkBack/large font/rotation, startup/frame/PSS/thermal measurements. Instrumentation APK compiled, connected tests not run. Release unsigned; no publication.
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
- Product spec (§6.11 active, §6.11.5 obsolete): `DESIGN.md`
