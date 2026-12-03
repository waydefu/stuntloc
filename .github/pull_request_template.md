## Summary
- Tracking IDs (e.g. `STL-xx`, slice number):
- Key changes:

## Product & Safety Boundaries
- [ ] Preserves Android mock location flag (`isMock() == true`) — no hiding or anti-detection bypass
- [ ] No attendance / check-in / clock-in framing or features

## Verification
- Automated (`./gradlew :core:test`, `:app:assembleDebug`, CI):
- On-device (device/OS, steps, evidence, or explicitly marked `NOT_RUN` with reason):
