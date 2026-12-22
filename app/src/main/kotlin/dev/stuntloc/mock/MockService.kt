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
import dev.stuntloc.route.GpxPoint
import dev.stuntloc.route.GpxTrack
import dev.stuntloc.route.RouteFix
import dev.stuntloc.route.RoutePlayer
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

/**
 * In-process handoff table for route coordinates passed to [MockService].
 *
 * Keeps arbitrarily large routes (up to [MAX_ROUTE_POINTS]) out of the shared Binder transaction buffer.
 */
internal object RoutePayloadStore {
    const val MAX_ROUTE_POINTS: Int = 200_000

    /** Route points plus, for a GPX track, what the file says beyond them. */
    class Payload(val points: List<LatLng>, val track: GpxTrack?, val recordedPace: Boolean)

    private data class Entry(val token: Long, val payload: Payload)

    private val nextToken = AtomicLong(1L)
    private val slot = AtomicReference<Entry?>(null)

    fun put(points: List<LatLng>, track: GpxTrack? = null, recordedPace: Boolean = false): Long? {
        if (points.isEmpty() || points.size > MAX_ROUTE_POINTS) return null
        val token = nextToken.getAndIncrement()
        slot.set(Entry(token, Payload(points.toList(), track, recordedPace)))
        return token
    }

    fun take(token: Long): List<LatLng>? = takePayload(token)?.points

    fun takePayload(token: Long): Payload? {
        val entry = slot.get() ?: return null
        if (entry.token != token) return null
        return if (slot.compareAndSet(entry, null)) entry.payload else null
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

    /**
     * Whether any test provider was potentially registered by this service instance.
     * Used in [onDestroy] to distinguish "SecurityException on cleanup when start() itself was denied before
     * registering anything" from "SecurityException after providers were already registered".
     */
    @Volatile private var providersStarted = false

    /** elapsedRealtime until which the loop skips pushing (debug stall, see onStartCommand). */
    @Volatile private var stallUntil = 0L

    /**
     * Orders "stop" and "restart" against "publish". The loop runs on Dispatchers.Default, so onDestroy and the loop
     * really run in parallel: on 2026-12-02 the loop posted its notification 215 ms after onDestroy, leaving an
     * ONGOING, non-foreground notification the user could not swipe away. Cancelling the job is not enough —
     * cancellation is only observed at the next suspension point, and notify() is not one. Once the gate is stopped,
     * or a newer start has begun, an old loop can publish no state, no notification, and cannot stopSelf().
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

        val request = intent?.let(Request::from) ?: run {
            val session = gate.begin()
            end(session, MockStateHolder.adoptRun(), MockState.Failed("沒有收到推送參數"))
            return START_NOT_STICKY
        }
        // From here the old loop (if any) is superseded: it may finish its current call but publishes nothing.
        val session = gate.begin()
        // The token the activity's tryStart() opened. A later start or stop request invalidates it at once, before
        // this service hears of it, so nothing published below can land on top of that request.
        val token = MockStateHolder.adoptRun()

        // 1. Permission, before startForeground. Getting this order wrong is a crash, not a warning.
        if (!hasLocationPermission()) {
            end(session, token, MockState.NeedLocationPermission)
            return START_NOT_STICKY
        }

        // 2. Location services on system-wide, or the providers go nowhere.
        if (!engine.isLocationEnabled()) {
            end(session, token, MockState.NeedLocationEnabled)
            return START_NOT_STICKY
        }

        // 3. Foreground, within the few seconds the system allows.
        val first = request.points.first()
        val progress = routeProgress(request.source, 0.0, hasLength = request.hasLength)
        liveUpdateDismissed = false
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(first, verified = false, progress = progress),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
            end(session, token, MockState.Failed("前景服務啟動失敗：${e.javaClass.simpleName}"))
            return START_NOT_STICKY
        }

        // 4. Providers, then the loop. Cancel the old loop first and serialize engine.start() behind any
        // in-flight binder call from the old loop via the session gate.
        val previous = loop
        previous?.cancel()

        val startResult = gate.runIfCurrent(session) {
            runCatching {
                // A denied op can turn the provider calls into silent no-ops. Report the gate and register nothing,
                // so a first run that was never granted leaves no cleanup obligation behind (issue #46).
                if (!engine.isMockLocationAllowed()) throw SecurityException("mock location AppOp not allowed")
                // Record the obligation before touching either provider; it survives process death.
                check(markCleanupPending(this)) { "could not persist the provider cleanup marker" }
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
            end(session, token, failureState)
            return START_NOT_STICKY
        }
        // The route this run plays, for the route page and Home's line; the draft may change under it (issue #42).
        if (request.source == MockSource.Route) {
            MockStateHolder.publishRoute(
                token,
                ActiveRoute(request.points, request.label, request.speedMps, request.loopRoute, request.recordedPace),
            )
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
                run(request, session, token)
                // Returning is the normal exit once the session ended (stop, restart or end()); anything else is a bug.
                gate.ifCurrent(session) { Log.w(TAG, "push loop returned without stopping the service") }
            } catch (e: CancellationException) {
                Log.w(TAG, "push loop cancelled: ${e.message}", e)
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "push loop failed", t)
                end(session, token, MockState.Failed("推送迴圈中斷：${t.javaClass.simpleName}"))
            }
        }
        return START_NOT_STICKY
    }

    /** Ends [session] with [state] — only if it is still the current one, so a superseded loop cannot stop a newer run. */
    private fun end(session: Long, token: Long, state: MockState) {
        gate.ifCurrent(session) {
            // A run the user has already replaced or stopped reports nothing and leaves the service to that request.
            if (MockStateHolder.publish(token, state)) stopSelf()
        }
    }

    private suspend fun run(request: Request, session: Long, token: Long) {
        val player = RoutePlayer(
            points = request.track?.points ?: request.points.map(::GpxPoint),
            speedMps = request.speedMps,
            loop = request.loopRoute,
            recordedPace = request.recordedPace,
        )
        val startedAt = SystemClock.elapsedRealtime()
        var pushes = 0L
        var verified = false
        var shown: Shown? = null

        // The first iteration probes rather than pushes blind, so a missing AppOps grant surfaces immediately
        // instead of after ten seconds of apparent success.
        while (currentCoroutineContext().isActive) {
            if (SystemClock.elapsedRealtime() < stallUntil) {
                delay(PUSH_INTERVAL_MS)
                continue
            }
            val fix = player.fixAt(SystemClock.elapsedRealtime() - startedAt)
            val target = fix.position
            val completed = request.source == MockSource.Route && fix.completed
            val motion = motionOf(request.source, fix)

            if (pushes % PROBE_EVERY == 0L) {
                val result = gate.runIfCurrent(session) {
                    probe.verify(target, request.accuracyM, motion)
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
                        end(session, token, MockState.Failed(reason))
                        return
                    }
                    MockProbe.Result.StaleReadback -> {
                        val reason = if (pushes == 0L) {
                            "首次推送後讀回過期位置，本次推送未生效，請確認是否已於開發人員選項選為模擬位置應用程式"
                        } else {
                            "讀回過期位置，本次推送未生效，請確認開發人員選項與定位服務"
                        }
                        end(session, token, MockState.Failed(reason))
                        return
                    }
                    MockProbe.Result.PositionMismatch -> {
                        end(session, token, MockState.Failed("讀回座標與推送值不符，無法確認模擬定位生效"))
                        return
                    }
                    // Never reported as verified: a location without the mock flag is the one thing this tool must
                    // not produce, so the run stops and says so instead of carrying on.
                    MockProbe.Result.UnflaggedReadback -> {
                        end(session, token, MockState.Failed("讀回的位置沒有模擬標記（isMock = false），已停止"))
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
                        end(session, token, nextState)
                        return
                    }
                }
            } else {
                // A failed push is not counted: pushCount drives the clock ring's lit cells.
                val pushResult = gate.runIfCurrent(session) {
                    engine.push(target, request.accuracyM, motion)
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
                    end(session, token, nextState)
                    return
                }
            }
            pushes++

            // Rebuilt only when it would read differently, plus once every PROBE_EVERY pushes: Android 14 lets the user
            // swipe a foreground service's notification away, and it is the one with the stop key, so it comes back.
            val progress =
                routeProgress(request.source, fix.fraction, completed, liveUpdateDismissed, request.hasLength)
            val showing = Shown(target, verified, completed, progress)
            val notification = if (showing != shown || pushes % PROBE_EVERY == 0L) {
                buildNotification(target, verified, completed, progress)
            } else {
                null
            }
            val pushElapsedMs = SystemClock.elapsedRealtime()
            var accepted = false
            val published = gate.ifCurrent(session) {
                accepted = MockStateHolder.publish(
                    token,
                    MockState.Running(
                        current = target,
                        source = request.source,
                        accuracyM = request.accuracyM,
                        verified = verified,
                        pushCount = pushes,
                        startedAtElapsedMs = startedAt,
                        lastPushElapsedMs = pushElapsedMs,
                        routeFraction = fix.fraction.toFloat()
                            .takeIf { request.source == MockSource.Route },
                        routeCompleted = completed,
                    ),
                )
                if (accepted && notification != null) {
                    notify(notification)
                    shown = showing
                }
            }
            if (!published || !accepted) return

            delay(PUSH_INTERVAL_MS)
        }
    }

    override fun onDestroy() {
        RoutePayloadStore.clear()
        MockStateHolder.tryStop()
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

        // Only a run that may have registered providers, in this process or one that died, has anything to clean up.
        val obligation = providersStarted || isCleanupPending(this)
        when (val outcome = cleanupOutcome(this, cleanup, obligation, MockStateHolder.state.value)) {
            CleanupOutcome.Confirmed -> {
                clearCleanupPending(this)
                providersStarted = false
                val current = MockStateHolder.state.value
                if (current is MockState.Running || current is MockState.Starting || current is MockState.Stopping) {
                    MockStateHolder.set(MockState.Idle)
                }
            }
            is CleanupOutcome.Unconfirmed -> MockStateHolder.set(outcome.state)
            CleanupOutcome.NothingToClean ->
                Log.w(TAG, "cleanup unconfirmed before providers started: ${describe(cleanup as CleanupResult.Failed)}")
        }
        super.onDestroy()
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
        progress: RouteProgress? = null,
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
        val dismissed = PendingIntent.getBroadcast(
            this,
            2,
            Intent(this, NotificationDismissedReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val statusTextRes = when {
            routeCompleted && verified -> R.string.push_route_completed_verified
            routeCompleted -> R.string.push_route_completed_unverified
            verified -> R.string.push_verified
            else -> R.string.push_unverified
        }

        return NotificationCompat.Builder(this, StuntLocApp.PUSH_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_stuntloc)
            .setColor(ContextCompat.getColor(this, R.color.stunt_brand))
            .setContentTitle(position.format())
            .setContentText(getString(statusTextRes))
            .setContentIntent(open)
            .addAction(0, getString(R.string.push_stop), stop)
            .setDeleteIntent(dismissed)
            .setOngoing(true)
            .setSilent(true)
            .apply {
                if (progress != null) {
                    // Out of 100. Before Android 16 the compat style draws the ordinary progress bar.
                    setStyle(NotificationCompat.ProgressStyle().setProgress(progress.percent))
                    if (progress.live) {
                        setRequestPromotedOngoing(true)
                        // Short enough for the status bar chip to show it whole.
                        setShortCriticalText("${progress.percent}%")
                    }
                }
            }
            .build()
    }

    /** What the notification on screen says. */
    private data class Shown(
        val position: LatLng,
        val verified: Boolean,
        val routeCompleted: Boolean,
        val progress: RouteProgress?,
    )

    /**
     * How far a route has come, for the notification.
     *
     * @property live ask Android 16+ to show it as a Live Update (status bar chip, top of the shade, lock screen)
     */
    internal data class RouteProgress(val percent: Int, val live: Boolean)

    /** Fixed point and route playback are the same thing: a fixed point is a one-point route at zero speed. */
    private class Request(
        val points: List<LatLng>,
        val speedMps: Double,
        val accuracyM: Float,
        val source: MockSource,
        val loopRoute: Boolean,
        val label: String?,
        val track: GpxTrack?,
        val recordedPace: Boolean,
    ) {
        /** False when every point is the same place. */
        val hasLength = points.any { it != points.first() }

        companion object {
            fun from(intent: Intent): Request? {
                if (!intent.hasExtra(EXTRA_ROUTE_TOKEN)) return null
                val token = intent.getLongExtra(EXTRA_ROUTE_TOKEN, -1L)
                if (token <= 0L) return null
                val payload = RoutePayloadStore.takePayload(token) ?: return null
                if (payload.points.isEmpty()) return null
                return Request(
                    points = payload.points,
                    track = payload.track,
                    recordedPace = payload.recordedPace,
                    speedMps = intent.getDoubleExtra(EXTRA_SPEED_MPS, 0.0),
                    accuracyM = intent.getFloatExtra(EXTRA_ACCURACY_M, DEFAULT_ACCURACY_M),
                    source = runCatching {
                        MockSource.valueOf(intent.getStringExtra(EXTRA_SOURCE) ?: "")
                    }.getOrDefault(MockSource.Fixed),
                    loopRoute = intent.getBooleanExtra(EXTRA_LOOP, false),
                    label = intent.getStringExtra(EXTRA_LABEL),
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
        private const val CLEANUP_PREFS = "mock_provider_cleanup"
        private const val CLEANUP_PENDING = "pending"

        /** Probe on the first push and every tenth after it. */
        private const val PROBE_EVERY = 10L

        private const val DEFAULT_ACCURACY_M = 5f

        private const val EXTRA_ROUTE_TOKEN = "route_token"
        private const val EXTRA_SPEED_MPS = "speed"
        private const val EXTRA_ACCURACY_M = "accuracy"
        private const val EXTRA_SOURCE = "source"
        private const val EXTRA_LOOP = "loop"
        private const val EXTRA_LABEL = "label"

        /**
         * Speed, bearing and altitude for a route, as a receiver on the way would report them. A fixed or scenario
         * point carries none: it is placed there, not driven there.
         */
        internal fun motionOf(source: MockSource, fix: RouteFix): Motion =
            if (source != MockSource.Route) {
                Motion()
            } else {
                Motion(fix.speedMps.toFloat(), fix.bearingDeg?.toFloat(), fix.elevationM)
            }

        /** Set by [NotificationDismissedReceiver], cleared by the next start. */
        @Volatile internal var liveUpdateDismissed = false

        /**
         * The progress the notification shows, or null for no bar: a fixed or scenario point goes nowhere, and neither
         * does a route without length. A finished route keeps its full bar but is no longer a Live Update, which is for
         * something still under way. That is [completed], not a fraction of 1: a recording that ends with a rest stands
         * at the end before it is over.
         */
        internal fun routeProgress(
            source: MockSource,
            fraction: Double,
            completed: Boolean = false,
            dismissed: Boolean = false,
            hasLength: Boolean = true,
        ): RouteProgress? = when {
            source != MockSource.Route || !hasLength -> null
            completed -> RouteProgress(100, live = false)
            else -> RouteProgress((fraction * 100).toInt(), live = !dismissed)
        }

        /** Must be called from a visible activity: `location` is a while-in-use foreground service type. */
        fun start(
            context: Context,
            points: List<LatLng>,
            source: MockSource,
            speedMps: Double = 0.0,
            accuracyM: Float = DEFAULT_ACCURACY_M,
            loopRoute: Boolean = false,
            label: String? = null,
        ) = launch(context, RoutePayloadStore.put(points), points, source, speedMps, accuracyM, loopRoute, label)

        /**
         * [start] for a GPX track, which also carries its elevations and, with [recordedPace], its own timing.
         * [speedMps] is the constant speed, or the average one when the recorded pace is used.
         */
        fun startTrack(
            context: Context,
            track: GpxTrack,
            speedMps: Double,
            loopRoute: Boolean,
            label: String?,
            recordedPace: Boolean,
        ) {
            val points = track.positions
            val token = RoutePayloadStore.put(points, track, recordedPace)
            launch(context, token, points, MockSource.Route, speedMps, DEFAULT_ACCURACY_M, loopRoute, label)
        }

        private fun launch(
            context: Context,
            storedToken: Long?,
            points: List<LatLng>,
            source: MockSource,
            speedMps: Double,
            accuracyM: Float,
            loopRoute: Boolean,
            label: String?,
        ) {
            val token = storedToken ?: throw IllegalArgumentException(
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
                .putExtra(EXTRA_LABEL, label)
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

        /**
         * stopService, never a service intent: onDestroy does the whole teardown (see StopReceiver for why).
         *
         * With no service running and an earlier cleanup unconfirmed ([MockState.needsCleanup]) this is the retry:
         * it removes the providers again here and only then lets the state go back to Idle.
         */
        @MainThread
        fun stop(context: Context) {
            RoutePayloadStore.clear()
            val transitioned = MockStateHolder.tryStop()
            val stopped = context.stopService(Intent(context, MockService::class.java))
            if (stopped) return
            val current = MockStateHolder.state.value
            if (current.needsCleanup) {
                // needsCleanup is itself the obligation: the state it came from already passed that test.
                when (val outcome = cleanupOutcome(context, MockEngine(context).stop(), obligation = true, current)) {
                    CleanupOutcome.Confirmed -> {
                        clearCleanupPending(context)
                        MockStateHolder.set(MockState.Idle)
                        MockStateHolder.noteCleanupConfirmed(SystemClock.elapsedRealtime())
                    }
                    is CleanupOutcome.Unconfirmed -> MockStateHolder.set(outcome.state)
                    CleanupOutcome.NothingToClean -> Unit
                }
            } else if (transitioned && current is MockState.Stopping) {
                MockStateHolder.set(MockState.Idle)
            }
        }

        /**
         * Removes test providers left by an earlier process (`onDestroy` never runs after a force stop, crash or
         * reinstall, and the system does not reliably clear them: seen on 2026-12-03). Called from
         * `Application.onCreate`, before any push can run in this process.
         *
         * A failure is shown only when the persistent marker says an earlier run registered providers; without it
         * there is nothing to restore, and a first run that was never granted must not raise an alarm (issue #46).
         */
        internal fun recoverLeftovers(context: Context) {
            val cleanup = MockEngine(context).removeLeftovers()
            val obligation = isCleanupPending(context)
            when (val outcome = cleanupOutcome(context, cleanup, obligation, MockStateHolder.state.value)) {
                CleanupOutcome.Confirmed -> clearCleanupPending(context)
                is CleanupOutcome.Unconfirmed -> MockStateHolder.set(outcome.state)
                CleanupOutcome.NothingToClean -> Log.w(
                    TAG,
                    "startup cleanup unconfirmed, no earlier run recorded: ${describe(cleanup as CleanupResult.Failed)}",
                )
            }
        }

        /**
         * What a cleanup attempt means, given whether providers may be registered ([obligation]: this run started
         * them, or the persistent marker says an earlier one did). Pure apart from [text], so the three callers
         * (onDestroy, the retry in [stop], [recoverLeftovers]) share one tested rule: an unconfirmed removal with no
         * obligation is noise, never an alarm (a first run that was never granted, a launch with no earlier run).
         */
        internal fun cleanupOutcome(
            cleanup: CleanupResult,
            obligation: Boolean,
            previous: MockState,
            text: (providers: String, retried: Boolean) -> String,
        ): CleanupOutcome = when {
            cleanup is CleanupResult.Cleaned -> CleanupOutcome.Confirmed
            !obligation -> CleanupOutcome.NothingToClean
            else -> CleanupOutcome.Unconfirmed(cleanupUnconfirmed(previous, cleanup as CleanupResult.Failed, text))
        }

        private fun cleanupOutcome(
            context: Context,
            cleanup: CleanupResult,
            obligation: Boolean,
            previous: MockState,
        ): CleanupOutcome = cleanupOutcome(cleanup, obligation, previous) { providers, retried ->
            context.getString(
                if (retried) R.string.cleanup_still_unconfirmed else R.string.cleanup_unconfirmed,
                providers,
            )
        }.also { outcome ->
            if (outcome is CleanupOutcome.Unconfirmed && cleanup is CleanupResult.Failed) {
                Log.e(TAG, "provider cleanup unconfirmed: ${describe(cleanup)}")
            }
        }

        /**
         * The state to show when the push has stopped but provider removal was not confirmed. Pure apart from the
         * [text] lookup, so the wording rules are unit-tested: a failure that ended the run stays visible ahead of
         * the cleanup notice, and a retry that fails again says so instead of repeating itself unchanged.
         */
        internal fun cleanupUnconfirmed(
            previous: MockState,
            cleanup: CleanupResult.Failed,
            text: (providers: String, retried: Boolean) -> String,
        ): MockState.Failed {
            val cause = when {
                previous is MockState.Failed && previous.needsCleanup -> previous.cause
                previous is MockState.Failed -> previous.reason
                else -> null
            }
            val notice = text(cleanup.failures.keys.joinToString("、"), previous.needsCleanup)
            return MockState.Failed(
                reason = listOfNotNull(cause, notice).joinToString("\n"),
                needsCleanup = true,
                cause = cause,
            )
        }

        private fun describe(cleanup: CleanupResult.Failed): String =
            cleanup.failures.entries.joinToString { (provider, error) -> "$provider: ${error.javaClass.simpleName}" }

        /**
         * Persistent "test providers may be registered" flag. Set before the first provider is added and cleared only
         * by a confirmed cleanup, so it outlives process death and tells residue apart from a run that never
         * registered anything.
         */
        private fun cleanupPrefs(context: Context) =
            context.getSharedPreferences(CLEANUP_PREFS, Context.MODE_PRIVATE)

        private fun markCleanupPending(context: Context): Boolean =
            cleanupPrefs(context).edit().putBoolean(CLEANUP_PENDING, true).commit()

        private fun isCleanupPending(context: Context): Boolean =
            cleanupPrefs(context).getBoolean(CLEANUP_PENDING, false)

        private fun clearCleanupPending(context: Context) {
            cleanupPrefs(context).edit().remove(CLEANUP_PENDING).apply()
        }
    }
}
