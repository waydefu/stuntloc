---
trigger: glob
globs: "app/src/**/mock/**, core/src/**/session/**, core/src/**/ring/**, app/src/**/MainActivity.kt"
---
# Mock Service, Session & Lifecycle Contracts (L2)

## Concurrency & Teardown
- `SessionGate` separates `stateLock` and `operationLock` (strict hierarchy `operationLock -> stateLock`, never inverted). `stop()` marks stopped under `stateLock` immediately, drains in-flight binder calls under `operationLock`, then runs cleanup.
- `MockService.stop()` must reset `MockState.Stopping -> Idle` if `stopService()` returns `false` (service already dead), and clear `RoutePayloadStore`.
- `onDestroy()` does not run on `force-stop`/reinstall/LMK; `StuntLocApp.onCreate()` calls `MockService.recoverLeftovers()`, which surfaces an unconfirmed cleanup only when the persistent `mock_provider_cleanup` marker says an earlier run registered providers (no false alarm for a first run that was never granted, #46).
- Never treat `IllegalArgumentException` on `removeTestProvider` as failure (means not registered); treat `SecurityException`, unexpected exceptions, or a clean return while the `android:mock_location` AppOp is denied (AOSP silent no-op) as `CleanupResult.Failed`. With providers possibly registered, surface `MockState.Failed(needsCleanup = true)` (push stopped, location recovery unconfirmed) instead of `Idle`; it blocks `tryStart()` until the stop key's cleanup retry succeeds. A retry that confirms the removal calls `MockStateHolder.noteCleanupConfirmed`; the home screen then says so and holds the main key for `CLEANUP_CONFIRMED_LOCK_MS` so the tap that retried cannot start a push.
- The cleanup marker is written (`commit()`) before the first `addTestProvider` and cleared only by a confirmed cleanup; `start` checks the AppOp first so a denied run registers nothing and records no obligation.

## Global Resource Bounds & Cross-Module Failures
- Single-item caps do not bound global memory: `RoutePayloadStore` is a single-slot `AtomicReference<Entry?>` (latest overwrites unconsumed payload, hard cap `MAX_ROUTE_POINTS = 200_000`), cleared in `stop()` and `onDestroy()`.
- The playing route is `MockStateHolder.activeRoute` (`ActiveRoute`: points, label, speed, loop), set by the service with `publishRoute(token, …)` once providers are up, and cleared by `tryStart`/`tryStop`/`adoptRun` and by any non-`Running` `publish`/`set`. UI that names or draws the playing route reads it, never the route page's draft (issue #42). In memory only; never put its points in a Bundle.
- `MockService.start()` throws `IllegalArgumentException` on empty or `> 200_000` points. When `MainActivity.push()` fails while a prior push loop was `Running`, stop the prior service before setting `MockState.Failed` so the old loop cannot overwrite the error within 1 second.

## Activity Context & Error Visibility
- Keep `MainActivity.pending` until `MockState.Running` or explicit stop/failure so `NeedDevOptionsSelection` can resume. Persist only single-point requests across recreation; cancel lost multi-point requests explicitly instead of pushing default target.
- Guard `MainActivity.open()` against `ActivityNotFoundException` before setting `awaitingDevOptions = true`.
- Surface `settingsWriteError` on `WelcomeScreen` (`Warning`) as well as `SettingsScreen` so first-run save failures never silently trap the user.
