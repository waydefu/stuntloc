package dev.stuntloc.mock

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.annotation.MainThread
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import dev.stuntloc.MainActivity
import dev.stuntloc.R
import dev.stuntloc.StuntLocApp
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.RouteWalker
import dev.stuntloc.session.SessionGate
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * In-process handoff table for route coordinates passed to [MockService].
 *
 * Keeps arbitrarily large routes (up to [MAX_ROUTE_POINTS]) out of the shared Binder transaction buffer.
 */
internal object RoutePayloadStore {
    const val MAX_ROUTE_POINTS: Int = 200_000

    private data class Entry(val token: Long, val points: List<LatLng>?)

    private val nextToken = AtomicLong(1L)
    private val slot = AtomicReference<Entry?>(null)

    fun put(points: List<LatLng>): Long? {
        if (points.isEmpty() || points.size > MAX_ROUTE_POINTS) return null
        val token = nextToken.getAndIncrement()
        slot.set(Entry(token, points.toList()))
        return token
    }

    fun isCurrent(token: Long): Boolean = slot.get()?.token == token

    fun hasCurrent(): Boolean = slot.get() != null

    fun take(token: Long): List<LatLng>? {
        val entry = slot.get() ?: return null
        if (entry.token != token) return null
        val points = entry.points ?: return null
        // Keep the request identity after transferring its route to the service.
        return if (slot.compareAndSet(entry, entry.copy(points = null))) points else null
    }

    fun remove(token: Long) {
        val entry = slot.get() ?: return
        if (entry.token != token) return
        slot.compareAndSet(entry, null)
    }

    fun clear() {
        slot.set(null)
    }

    internal fun clearForTest() = clear()
}

/**
 * Pushes mock locations for as long as it runs.
 *
 * Startup order is fixed by the platform, not by preference: a `location` foreground service throws
 * SecurityException on Android 14+ if the runtime location permission is not already held when `startForeground`
 * is called. So the permission check comes first, then `startForeground`, then the provider work.
 *
 * `location` has no execution time limit (the Android 15 timeouts are for `dataSync` and `mediaProcessing`), which
 * is what makes a long test run possible. The push loop is a coroutine on [lifecycleScope] rather than WorkManager
 * or JobScheduler, because Android 16 restricts their quota while a foreground service is running.
 *
 * Nothing starts this from BOOT_COMPLETED: `location` is a while-in-use type, so it has to be started from a
 * visible activity unless the app holds ACCESS_BACKGROUND_LOCATION.
 */
class MockService : LifecycleService() {

    private lateinit var engine: MockEngine
    private lateinit var probe: MockProbe
    private var loop: Job? = null
    private var activeToken: Long? = null

    /**
     * Whether any test provider was potentially registered by this service instance.
     * Used in [onDestroy] to distinguish "SecurityException on cleanup when start() itself was denied before
     * registering anything" from "SecurityException after providers were already registered".
     */
    @Volatile private var providersStarted = false

    /** elapsedRealtime until which the loop skips pushing (debug stall, see onStartCommand). */
    @Volatile private var stallUntil = 0L

    /**
     * Drains background provider operations before restarting or tearing down the service. UI state and
     * notifications are committed on Main, with the same request identity used by the Activity handoff.
     */
    private val gate = SessionGate()

    /**
     * Keeps the CPU running (not the screen) while pushing. delay() is driven by uptime, which stops when the CPU
     * suspends, so without this the pushes freeze as soon as the screen turns off.
     *
     * Not reference counted, so acquiring again on a second start is harmless. No timeout on purpose: a test run
     * lasts as long as the user wants, and the lock is released in onDestroy, which every exit path reaches.
     */
    private val wakeLock: PowerManager.WakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "stuntloc:push")
            .apply { setReferenceCounted(false) }
    }

    override fun onCreate() {
        super.onCreate()
        engine = MockEngine(this)
        probe = MockProbe(engine)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        // Debug builds only: hold the push loop for a few seconds without stopping it, so the clock ring's gap
        // drawing can be checked on a device (DESIGN.md §6.11.6 item 3). Sent via MainActivity's debug intent.
        if (intent?.action == ACTION_DEBUG_STALL && applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            stallUntil = SystemClock.elapsedRealtime() + DEBUG_STALL_MS
            Log.i(TAG, "debug stall for $DEBUG_STALL_MS ms")
            if (loop == null) stopSelf()
            return START_NOT_STICKY
        }

        val token = intent?.getLongExtra(EXTRA_ROUTE_TOKEN, 0L) ?: 0L
        if (!RoutePayloadStore.isCurrent(token)) {
            // A stopped or replaced request may still be queued by Android.
            if (!RoutePayloadStore.hasCurrent()) stopSelfResult(startId)
            return START_NOT_STICKY
        }
        if (activeToken == token) return START_NOT_STICKY
        val request = intent?.let { Request.from(it, token) } ?: run {
            end(token, MockState.Failed("沒有收到推送參數"))
            return START_NOT_STICKY
        }
        activeToken = token
        val session = gate.begin()
        if (MockStateHolder.state.value !is MockState.Starting) {
            MockStateHolder.set(MockState.Starting)
        }

        // 1. Permission, before startForeground. Getting this order wrong is a crash, not a warning.
        if (!hasLocationPermission()) {
            end(token, MockState.NeedLocationPermission)
            return START_NOT_STICKY
        }

        // 2. Location services on system-wide, or the providers go nowhere.
        if (!engine.isLocationEnabled()) {
            end(token, MockState.NeedLocationEnabled)
            return START_NOT_STICKY
        }

        // 3. Foreground, within the few seconds the system allows.
        val first = request.points.first()
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(first, verified = false),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
            end(token, MockState.Failed("前景服務啟動失敗：${e.javaClass.simpleName}"))
            return START_NOT_STICKY
        }

        // 4. Providers, then the loop. Cancel the old loop first and serialize engine.start() behind any
        // in-flight binder call from the old loop via the session gate.
        val previous = loop
        previous?.cancel()

        val startResult = gate.runIfCurrent(session) {
            runCatching {
                if (!engine.isMockLocationAllowed()) throw SecurityException("Mock location AppOp is not allowed")
                // Record the obligation before touching either provider, including across process death.
                check(cleanupPreferences(this).edit().putBoolean(CLEANUP_PENDING, true).commit())
                providersStarted = true
                engine.start().getOrThrow()
                @Suppress("WakelockTimeout") // released in onDestroy; see the field's comment
                wakeLock.acquire()
            }
        } ?: return START_NOT_STICKY

        startResult.exceptionOrNull()?.let {
            Log.e(TAG, "addTestProvider failed", it)
            val failureState = if (it is SecurityException) {
                MockState.NeedDevOptionsSelection
            } else {
                MockState.Failed("註冊模擬提供者失敗：${it.javaClass.simpleName}")
            }
            end(token, failureState)
            return START_NOT_STICKY
        }
        // Every way out of the loop leaves a trace. On 2026-12-02 the loop stopped after its first push while the
        // service stayed foreground with its notification up — and logged nothing, because a coroutine ended by
        // cancellation is silent. A tool whose failure mode is "looks fine, does nothing" must not be quiet.
        // Dispatchers.Default, not the main thread. The loop makes blocking binder calls (setTestProviderLocation,
        // getLastKnownLocation) that never belonged on the main thread. And on this HyperOS device, the loop running
        // on Main pushed once and then never woke from delay(): a jdb dump showed the main looper idle in
        // nativePollOnce with the coroutine's resume message never delivered (root cause on the looper side not
        // established). On Default, delay() is timed by kotlinx's own scheduler thread and never touches the Looper.
        loop = lifecycleScope.launch(Dispatchers.Default) {
            try {
                // Never two loops pushing at once: the old one must be out of its binder call before this one starts.
                previous?.join()
                val walker = RouteWalker(request.points)
                run(request, walker, session, token)
                // Returning is the normal exit once the session ended (stop, restart or end()); anything else is a bug.
                if (RoutePayloadStore.isCurrent(token)) {
                    Log.w(TAG, "push loop returned without stopping the service")
                }
            } catch (e: CancellationException) {
                Log.w(TAG, "push loop cancelled: ${e.message}", e)
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "push loop failed", t)
                end(token, MockState.Failed("推送迴圈中斷：${t.javaClass.simpleName}"))
            }
        }
        return START_NOT_STICKY
    }

    private fun end(token: Long, state: MockState) {
        // Validate and finish on the same dispatcher that accepts new start/stop requests.
        lifecycleScope.launch(Dispatchers.Main.immediate) {
            if (!RoutePayloadStore.isCurrent(token)) return@launch
            RoutePayloadStore.remove(token)
            MockStateHolder.set(state)
            stopSelf()
        }
    }

    private suspend fun run(request: Request, walker: RouteWalker, session: Long, token: Long) {
        val startedAt = SystemClock.elapsedRealtime()
        var pushes = 0L
        var verified = false
        val totalMetres = walker.totalMetres

        // The first iteration probes rather than pushes blind, so a missing AppOps grant surfaces immediately
        // instead of after ten seconds of apparent success.
        while (currentCoroutineContext().isActive && RoutePayloadStore.isCurrent(token)) {
            if (SystemClock.elapsedRealtime() < stallUntil) {
                delay(PUSH_INTERVAL_MS)
                continue
            }
            val elapsedMs = SystemClock.elapsedRealtime() - startedAt
            val travelled = request.speedMps * (elapsedMs / 1000.0)
            val along = if (request.loopRoute && totalMetres > 0.0) {
                travelled % totalMetres
            } else {
                travelled
            }
            val target = walker.positionAt(along)
            val completed = isRouteCompleted(
                source = request.source,
                loopRoute = request.loopRoute,
                travelledMetres = travelled,
                totalMetres = totalMetres,
            )

            if (pushes % PROBE_EVERY == 0L) {
                val result = gate.runIfCurrent(session) {
                    probe.verify(target, request.accuracyM)
                } ?: return
                Log.i(TAG, "probe at push $pushes: $result")
                when (result) {
                    MockProbe.Result.Verified -> verified = true
                    MockProbe.Result.NoReadback -> {
                        val reason = if (pushes == 0L) {
                            "首次推送後未讀回任何位置，請確認開發人員選項與定位服務"
                        } else {
                            "未讀回任何位置，請確認開發人員選項與定位服務"
                        }
                        end(token, MockState.Failed(reason))
                        return
                    }
                    MockProbe.Result.StaleReadback -> {
                        val reason = if (pushes == 0L) {
                            "首次推送後讀回過期位置，本次推送未生效，請確認是否已於開發人員選項選為模擬位置應用程式"
                        } else {
                            "讀回過期位置，本次推送未生效，請確認開發人員選項與定位服務"
                        }
                        end(token, MockState.Failed(reason))
                        return
                    }
                    MockProbe.Result.PositionMismatch -> {
                        end(token, MockState.Failed("讀回座標與推送值不符，無法確認模擬定位生效"))
                        return
                    }
                    // Never reported as verified: a location without the mock flag is the one thing this tool must
                    // not produce, so the run stops and says so instead of carrying on.
                    MockProbe.Result.UnflaggedReadback -> {
                        end(token, MockState.Failed("讀回的位置沒有模擬標記（isMock = false），已停止"))
                        return
                    }
                    is MockProbe.Result.Error -> {
                        val nextState = when {
                            result.cause is SecurityException && !hasLocationPermission() ->
                                MockState.NeedLocationPermission
                            result.cause is SecurityException ->
                                MockState.NeedDevOptionsSelection
                            else ->
                                MockState.Failed("推送或讀回失敗：${result.cause.javaClass.simpleName}")
                        }
                        end(token, nextState)
                        return
                    }
                }
            } else {
                // A failed push is not counted: pushCount drives the clock ring's lit cells.
                val pushResult = gate.runIfCurrent(session) {
                    engine.push(target, request.accuracyM)
                } ?: return
                pushResult.exceptionOrNull()?.let {
                    val nextState = when {
                        it is SecurityException && !hasLocationPermission() ->
                            MockState.NeedLocationPermission
                        it is SecurityException ->
                            MockState.NeedDevOptionsSelection
                        else ->
                            MockState.Failed("推送被拒：${it.javaClass.simpleName}")
                    }
                    end(token, nextState)
                    return
                }
            }
            pushes++
            trace(pushes, "pushed")

            val notification = buildNotification(target, verified, completed)
            trace(pushes, "notification built")
            val pushElapsedMs = SystemClock.elapsedRealtime()
            val published = withContext(Dispatchers.Main.immediate) {
                if (!RoutePayloadStore.isCurrent(token)) return@withContext false
                MockStateHolder.set(
                    MockState.Running(
                        current = target,
                        source = request.source,
                        accuracyM = request.accuracyM,
                        verified = verified,
                        pushCount = pushes,
                        startedAtElapsedMs = startedAt,
                        lastPushElapsedMs = pushElapsedMs,
                        routeFraction = walker.fractionAt(along).toFloat()
                            .takeIf { request.source == MockSource.Route },
                        routeCompleted = completed,
                    ),
                )
                notify(notification)
                true
            }
            if (!published) return
            trace(pushes, "published")

            delay(PUSH_INTERVAL_MS)
            trace(pushes, "woke")
        }
    }

    override fun onDestroy() {
        activeToken?.let(RoutePayloadStore::remove)
        val newerRequestPending = RoutePayloadStore.hasCurrent()
        if (!newerRequestPending) MockStateHolder.tryStop()
        // First: mark the gate stopped immediately, wait for any active push/verify/publish to drain, then clean up
        // notifications, wakelock and test providers strictly after the last resource operation finishes.
        val cleanup = gate.stop {
            loop?.cancel()
            // Belt and braces: removes a notification the loop posted just before the flag was set, which would
            // otherwise outlive the foreground service as a plain ongoing notification.
            NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID)
            if (wakeLock.isHeld) wakeLock.release()
            // Must happen on every exit path: a test provider left registered freezes the device's GPS on the last
            // fake coordinate for every other app, invisibly.
            engine.stop()
        }

        val pendingCleanup = cleanupPreferences(this).getBoolean(CLEANUP_PENDING, false)
        if (cleanup is CleanupResult.Cleaned) clearCleanupMarker(this)
        if (newerRequestPending) {
            if (cleanup is CleanupResult.Failed && pendingCleanup) {
                // The replacement must not conceal an unresolved cleanup from this service.
                RoutePayloadStore.clear()
                MockStateHolder.set(cleanupFailure(this, cleanup))
            }
            super.onDestroy()
            return
        }
        when (cleanup) {
            CleanupResult.Cleaned -> {
                providersStarted = false
                val current = MockStateHolder.state.value
                if (current is MockState.Running || current is MockState.Starting || current is MockState.Stopping) {
                    MockStateHolder.set(MockState.Idle)
                }
            }
            is CleanupResult.Failed -> {
                val current = MockStateHolder.state.value
                val onlySecurityBeforeStart = !providersStarted && !pendingCleanup &&
                    (current is MockState.NeedLocationPermission ||
                        current is MockState.NeedLocationEnabled ||
                        current is MockState.NeedDevOptionsSelection) &&
                    cleanup.failures.values.all { it is SecurityException }
                if (onlySecurityBeforeStart) {
                    Log.w(TAG, "cleanup unconfirmed before providers started: ${cleanup.failures.keys}")
                } else {
                    MockStateHolder.set(cleanupFailure(this, cleanup))
                }
            }
        }
        super.onDestroy()
    }

    /**
     * Step-by-step trace of the first few loop iterations, to find which call the loop stalls in on HyperOS
     * (2026-12-02: it pushes once and never iterates again). Only the first iterations are traced so a healthy run
     * does not spam the log. Remove once the stall is explained.
     */
    private fun trace(push: Long, step: String) {
        if (push <= TRACE_PUSHES) Log.d(TAG, "trace push=$push $step")
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Updates the foreground notification. On API 33+ this silently does nothing without POST_NOTIFICATIONS, so
     * the UI asks for that permission; the service keeps pushing either way, it just goes unseen in the shade.
     */
    private fun notify(notification: Notification) {
        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS missing on API 33+; UI surfaces the missing-notification banner (STL-12).
        } catch (_: RuntimeException) {
            // Non-fatal notification update failure; pushing continues.
        }
    }

    /**
     * The notification is the only place the current coordinate is visible once the app is backgrounded, so it
     * carries the coordinate and whether the push is verified, not just "running".
     */
    private fun buildNotification(
        position: LatLng,
        verified: Boolean,
        routeCompleted: Boolean = false,
    ): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // A broadcast to StopReceiver, not a service intent — see StopReceiver for the crash a
        // getForegroundService() stop action caused.
        val stop = PendingIntent.getBroadcast(
            this,
            1,
            Intent(this, StopReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val statusTextRes = when {
            routeCompleted && verified -> R.string.push_route_completed_verified
            routeCompleted -> R.string.push_route_completed_unverified
            verified -> R.string.push_verified
            else -> R.string.push_unverified
        }

        return NotificationCompat.Builder(this, StuntLocApp.PUSH_CHANNEL_ID)
            // Placeholder: swap for a project drawable once there is one.
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(position.format())
            .setContentText(getString(statusTextRes))
            .setContentIntent(open)
            .addAction(0, getString(R.string.push_stop), stop)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    /** Fixed point and route playback are the same thing: a fixed point is a one-point route at zero speed. */
    private class Request(
        val points: List<LatLng>,
        val speedMps: Double,
        val accuracyM: Float,
        val source: MockSource,
        val loopRoute: Boolean,
    ) {
        companion object {
            fun from(intent: Intent, token: Long): Request? {
                val points = RoutePayloadStore.take(token) ?: return null
                if (points.isEmpty()) return null
                return Request(
                    points = points,
                    speedMps = intent.getDoubleExtra(EXTRA_SPEED_MPS, 0.0),
                    accuracyM = intent.getFloatExtra(EXTRA_ACCURACY_M, DEFAULT_ACCURACY_M),
                    source = runCatching {
                        MockSource.valueOf(intent.getStringExtra(EXTRA_SOURCE) ?: "")
                    }.getOrDefault(MockSource.Fixed),
                    loopRoute = intent.getBooleanExtra(EXTRA_LOOP, false),
                )
            }
        }
    }

    companion object {
        private const val TAG = "MockService"
        private const val NOTIFICATION_ID = 1
        private const val PUSH_INTERVAL_MS = 1_000L
        private const val ACTION_DEBUG_STALL = "dev.stuntloc.DEBUG_STALL"
        private const val DEBUG_STALL_MS = 5_000L
        private const val CLEANUP_PENDING = "pending"

        /** Probe on the first push and every tenth after it. */
        private const val PROBE_EVERY = 10L

        private const val DEFAULT_ACCURACY_M = 5f
        private const val TRACE_PUSHES = 3L

        private const val EXTRA_ROUTE_TOKEN = "route_token"
        private const val EXTRA_SPEED_MPS = "speed"
        private const val EXTRA_ACCURACY_M = "accuracy"
        private const val EXTRA_SOURCE = "source"
        private const val EXTRA_LOOP = "loop"

        /**
         * Returns `true` when a non-looping [MockSource.Route] run has reached or passed the end of the route.
         */
        internal fun isRouteCompleted(
            source: MockSource,
            loopRoute: Boolean,
            travelledMetres: Double,
            totalMetres: Double,
        ): Boolean =
            source == MockSource.Route &&
                !loopRoute &&
                travelledMetres.isFinite() &&
                totalMetres.isFinite() &&
                travelledMetres >= totalMetres

        /** Must be called from a visible activity: `location` is a while-in-use foreground service type. */
        @MainThread
        fun start(
            context: Context,
            points: List<LatLng>,
            source: MockSource,
            speedMps: Double = 0.0,
            accuracyM: Float = DEFAULT_ACCURACY_M,
            loopRoute: Boolean = false,
        ) {
            val token = RoutePayloadStore.put(points) ?: throw IllegalArgumentException(
                if (points.isEmpty()) {
                    context.getString(R.string.failed_route_empty)
                } else {
                    context.getString(R.string.failed_route_too_large)
                },
            )
            val intent = Intent(context, MockService::class.java)
                .putExtra(EXTRA_ROUTE_TOKEN, token)
                .putExtra(EXTRA_SPEED_MPS, speedMps)
                .putExtra(EXTRA_ACCURACY_M, accuracyM)
                .putExtra(EXTRA_SOURCE, source.name)
                .putExtra(EXTRA_LOOP, loopRoute)
            try {
                context.startForegroundService(intent)
            } catch (t: Throwable) {
                RoutePayloadStore.remove(token)
                throw t
            }
        }

        /** Debug builds only (checked in onStartCommand): hold the push loop for a few seconds. */
        fun debugStall(context: Context) {
            context.startService(Intent(context, MockService::class.java).setAction(ACTION_DEBUG_STALL))
        }

        private fun cleanupPreferences(context: Context) =
            context.getSharedPreferences("mock_provider_cleanup", Context.MODE_PRIVATE)

        private fun clearCleanupMarker(context: Context) {
            cleanupPreferences(context).edit().remove(CLEANUP_PENDING).apply()
        }

        internal fun recoverMockProviders(context: Context) {
            when (val cleanup = MockEngine(context).stop()) {
                CleanupResult.Cleaned -> clearCleanupMarker(context)
                is CleanupResult.Failed -> {
                    if (cleanupPreferences(context).getBoolean(CLEANUP_PENDING, false)) {
                        MockStateHolder.set(cleanupFailure(context, cleanup))
                    } else {
                        Log.w(TAG, "Startup provider cleanup unconfirmed: ${cleanup.failures.keys}")
                    }
                }
            }
        }

        private fun cleanupFailure(context: Context, cleanup: CleanupResult.Failed): MockState.Failed {
            val details = cleanup.failures.entries.joinToString { (provider, error) ->
                "$provider: ${error.javaClass.simpleName}"
            }
            Log.e(TAG, "cleanup failed: $details")
            return MockState.Failed(context.getString(R.string.cleanup_unconfirmed), needsCleanup = true)
        }

        /** stopService, never a service intent: onDestroy does the whole teardown (see StopReceiver for why). */
        @MainThread
        fun stop(context: Context) {
            RoutePayloadStore.clear()
            val transitioned = MockStateHolder.tryStop()
            val stopped = context.stopService(Intent(context, MockService::class.java))
            if (stopped) return
            if (MockStateHolder.state.value.needsCleanup) {
                val restored = when (val cleanup = MockEngine(context).stop()) {
                    CleanupResult.Cleaned -> {
                        clearCleanupMarker(context)
                        MockState.Idle
                    }
                    is CleanupResult.Failed -> cleanupFailure(context, cleanup)
                }
                MockStateHolder.set(restored)
            } else if (transitioned && MockStateHolder.state.value is MockState.Stopping) {
                MockStateHolder.set(MockState.Idle)
            }
        }
    }
}
