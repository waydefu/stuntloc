---
trigger: always_on
---
# StuntLoc Core Invariants (L0)

## Product & Legal Boundaries
- Authorized location testing only. Preserve Android's system-forced `isMock() == true` flag; never hide mock flags, add anti-detection bypasses, or frame features for attendance/check-in/clock-in.
- Keep Stop controls reachable from active runs, preserve API 31/32 compatibility (`minSdk 31`, `targetSdk 36`, `compileSdk 37.2`, `jvmToolchain(21)`), and keep map roads, labels, `poi_transit`, and OSM attribution intact.

## Build, Verification & Evidence Discipline
- Local Android builds/tests: `./gradlew` on x86-64; on aarch64 Linux use `tools/build-apk.sh` (its header documents `STUNTLOC_AAPT2`, `STUNTLOC_GRADLE`, `STUNTLOC_RUNNER`). Unit tests are `:core:test` and `:app:testDebugUnitTest`.
- Host-specific build commands, device access and red lines live in the untracked `local/HOST.md` of the main checkout. When it exists it is mandatory and overrides the generic defaults here.
- Never conflate coverage with device sign-off: `CI PASS != exception paths complete`, `JVM_VERIFIED != DEVICE_VERIFIED`, `NOT_RUN != PASS`. Mark unexecuted device checks `NOT_RUN`.
- Use Ponytail Full (smallest complete change, no speculative wrappers/deps) and run independent cross-review (`ponytail-review`) before merging. After fixing a bug, check secondary regressions and verify errors reach the UI.

## Frozen Interfaces (W0–W3.5)
- `MockService.start(...)` keeps its signature (routes pass via in-process `RoutePayloadStore` single-slot token).
- `MockState.Running` keeps existing fields (appends only defaulted `routeCompleted: Boolean = false`).

## Memory Entry (Progressive Disclosure)
- Start tasks by reading L1 index: `docs/memory/INDEX.md` (status, decisions, L2/L3 map).
- L2 domain rules load automatically via `.agents/rules/` (`glob` / `model_decision`); device runbook lives in `.agents/skills/stuntloc-device-verify/SKILL.md`.
- L3 historical specs & review archives (`DESIGN.md`, `docs/reviews/*`) are reference-only; read targeted line ranges on demand.
