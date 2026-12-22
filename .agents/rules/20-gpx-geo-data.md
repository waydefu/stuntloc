---
trigger: glob
globs: "core/src/**/route/**, core/src/**/geo/**, core/src/**/io/**, app/src/**/data/**, app/src/**/ui/RoutePanel.kt, app/src/**/ui/RouteDraftStore.kt, app/src/**/ui/FencePanel.kt, app/src/**/ui/PointPanel.kt, app/src/**/ui/SearchPage.kt, app/src/**/ui/HomeState.kt, app/src/**/ui/HomeMap.kt, app/src/**/ui/HomeCamera.kt, app/src/**/ui/HomeAlerts.kt, app/src/**/ui/MapLayers.kt, app/src/**/ui/SettingsScreen.kt, app/src/**/ui/StuntApp.kt, app/src/**/ui/HomeScreen.kt"
---
# GPX, Geo, DataStore, Map & Search Contracts (L2)

## GPX & Geo Invariants
- `GpxParser`: enforce `<gpx>` root and allowlist namespace (`null`, GPX 1.0, GPX 1.1); query via `getElementsByTagNameNS(ns, ...)` (never `"*"`). Scan DOCTYPE before DOM (Android `DocumentBuilderFactory` rejects Xerces-only features). Ignore non-finite `<ele>` (`null`); reject non-finite `GpxPoint.elevationM`. Split multi-`<trkseg>` into separate tracks; keep both `<trk>` and `<rte>`.
- `Interpolator` & `Scenarios`: reject non-finite inputs (`require(isFinite())`); use deterministic orthogonal great-circle interpolation when `omega > PI - 1e-7`; cap geofence radius at `MAX_RADIUS_METRES = 1_000_000.0` (mirror in `FencePanel`).
- Main thread & UI: build `RouteWalker` on `Dispatchers.Default` (service) and precompute track distances off the main thread, on the bounded import executor (`RouteDraftStore`). Block `> 200,000` point tracks before starting. In `FencePanel`, never key `rememberSaveable` on async `settings.radiusM` (resets cursor mid-typing); sync via `LaunchedEffect` only on numeric mismatch.

## DataStore, Blocking APIs & Privacy
- `SettingsStore`: attach `ReplaceFileCorruptionHandler { emptyPreferences() }`. Never end the Flow with `.catch` alone (permanent termination stops future UI updates); use `retryWhen` woken by `retryTrigger` on successful writes. Validate all persisted fields against safe bounds.
- `PlaceSearch`: `withTimeoutOrNull` over `withContext(Dispatchers.IO)` cannot interrupt blocking API 31/32 `Geocoder.getFromLocationName`. Isolate blocking calls via `runBlockingCancellable` (`suspendCancellableCoroutine` + executor) and always rethrow `CancellationException`.
- `MapStyleLoader` & logging: enforce HTTPS-only (no cleartext `http://`, no unbounded `BaseStyle.Uri` fallback; show retry UI on `HomeScreen`, the only page with a map), cap cache at 4 LRU entries, redact paths (`scheme://host/<redacted>`), and wrap `load()` failures in URL-free summaries so API keys never leak to logs or UI. `MockProbe` logs distance buckets, never raw coordinates.
- `poi_r1/r7/r20` drop policy (`DESIGN.md:1072`) vs `v3-visual-quality-baseline.md:32` is an open W6 (`VQ03`/`VQ08`) measured decision—do not silently change without device glyph-load data.
