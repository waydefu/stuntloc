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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
            fail("沒有收到推送參數")
            return START_NOT_STICKY
        }
        // From here the old loop (if any) is superseded: it may finish its current call but publishes nothing.
        val session = gate.begin()

        // 1. Permission, before startForeground. Getting this order wrong is a crash, not a warning.
        if (!hasLocationPermission()) {
            MockStateHolder.set(MockState.NeedLocationPermission)
            stopSelf()
            return START_NOT_STICKY
        }

        // 2. Location services on system-wide, or the providers go nowhere.
        if (!engine.isLocationEnabled()) {
            MockStateHolder.set(MockState.NeedLocationEnabled)
            stopSelf()
            return START_NOT_STICKY
        }

        // 3. Foreground, within the few seconds the system allows.
        val first = request.walker.positionAt(0.0)
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(first, verified = false),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
            fail("前景服務啟動失敗：${e.javaClass.simpleName}")
            stopSelf()
            return START_NOT_STICKY
        }

        // 4. Providers, then the loop.
        engine.start().exceptionOrNull()?.let {
            Log.e(TAG, "addTestProvider failed", it)
            MockStateHolder.set(MockState.NeedDevOptionsSelection)
            stopSelf()
            return START_NOT_STICKY
        }

        @Suppress("WakelockTimeout") // released in onDestroy; see the field's comment
        wakeLock.acquire()

        val previous = loop
        previous?.cancel()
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
                run(request, session)
                // Returning is the normal exit once the session ended (stop, restart or end()); anything else is a bug.
                gate.ifCurrent(session) { Log.w(TAG, "push loop returned without stopping the service") }
            } catch (e: CancellationException) {
                Log.w(TAG, "push loop cancelled: ${e.message}", e)
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "push loop failed", t)
                end(session, MockState.Failed("推送迴圈中斷：${t.javaClass.simpleName}"))
            }
        }
        return START_NOT_STICKY
    }

    /** Ends [session] with [state] — only if it is still the current one, so a superseded loop cannot stop a newer run. */
    private fun end(session: Long, state: MockState) {
        gate.ifCurrent(session) {
            MockStateHolder.set(state)
            stopSelf()
        }
    }

    private suspend fun run(request: Request, session: Long) {
        val startedAt = SystemClock.elapsedRealtime()
        var pushes = 0L
        var verified = false

        // The first iteration probes rather than pushes blind, so a missing AppOps grant surfaces immediately
        // instead of after ten seconds of apparent success.
        while (currentCoroutineContext().isActive) {
            if (SystemClock.elapsedRealtime() < stallUntil) {
                delay(PUSH_INTERVAL_MS)
                continue
            }
            val elapsedMs = SystemClock.elapsedRealtime() - startedAt
            val travelled = request.speedMps * (elapsedMs / 1000.0)
            val along = if (request.loopRoute && request.walker.totalMetres > 0.0) {
                travelled % request.walker.totalMetres
            } else {
                travelled
            }
            val target = request.walker.positionAt(along)

            if (pushes % PROBE_EVERY == 0L) {
                val result = probe.verify(target, request.accuracyM)
                Log.i(TAG, "probe at push $pushes: $result")
                when (result) {
                    MockProbe.Result.Verified -> verified = true
                    MockProbe.Result.NotGranted -> {
                        end(session, MockState.NeedDevOptionsSelection)
                        return
                    }
                    // Never reported as verified: a location without the mock flag is the one thing this tool must
                    // not produce, so the run stops and says so instead of carrying on.
                    MockProbe.Result.UnflaggedReadback -> {
                        end(session, MockState.Failed("讀回的位置沒有模擬標記（isMock = false），已停止"))
                        return
                    }
                    is MockProbe.Result.Error -> {
                        end(session, MockState.Failed("推送被拒：${result.cause.javaClass.simpleName}"))
                        return
                    }
                }
            } else {
                // A failed push is not counted: pushCount drives the clock ring's lit cells.
                engine.push(target, request.accuracyM).exceptionOrNull()?.let {
                    end(session, MockState.Failed("推送被拒：${it.javaClass.simpleName}"))
                    return
                }
            }
            pushes++
            trace(pushes, "pushed")

            val notification = buildNotification(target, verified)
            trace(pushes, "notification built")
            val published = gate.ifCurrent(session) {
                MockStateHolder.set(
                    MockState.Running(
                        current = target,
                        source = request.source,
                        accuracyM = request.accuracyM,
                        verified = verified,
                        pushCount = pushes,
                        startedAtElapsedMs = startedAt,
                        routeFraction = request.walker.fractionAt(along).toFloat()
                            .takeIf { request.source == MockSource.Route },
                    ),
                )
                notify(notification)
            }
            if (!published) return
            trace(pushes, "published")

            delay(PUSH_INTERVAL_MS)
            trace(pushes, "woke")
        }
    }

    override fun onDestroy() {
        // First: from here on no loop can publish anything (see gate).
        gate.stop()
        loop?.cancel()
        // Belt and braces: removes a notification the loop posted just before the flag was set, which would
        // otherwise outlive the foreground service as a plain ongoing notification.
        NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID)
        if (wakeLock.isHeld) wakeLock.release()
        // Must happen on every exit path: a test provider left registered freezes the device's GPS on the last
        // fake coordinate for every other app, invisibly.
        engine.stop()
        if (MockStateHolder.state.value is MockState.Running) {
            MockStateHolder.set(MockState.Idle)
        }
        super.onDestroy()
    }

    private fun fail(reason: String) = MockStateHolder.set(MockState.Failed(reason))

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
        runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification) }
    }

    /**
     * The notification is the only place the current coordinate is visible once the app is backgrounded, so it
     * carries the coordinate and whether the push is verified, not just "running".
     */
    private fun buildNotification(position: LatLng, verified: Boolean): Notification {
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

        return NotificationCompat.Builder(this, StuntLocApp.PUSH_CHANNEL_ID)
            // Placeholder: swap for a project drawable once there is one.
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(position.format())
            .setContentText(
                getString(if (verified) R.string.push_verified else R.string.push_unverified),
            )
            .setContentIntent(open)
            .addAction(0, getString(R.string.push_stop), stop)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    /** Fixed point and route playback are the same thing: a fixed point is a one-point route at zero speed. */
    private class Request(
        val walker: RouteWalker,
        val speedMps: Double,
        val accuracyM: Float,
        val source: MockSource,
        val loopRoute: Boolean,
    ) {
        companion object {
            fun from(intent: Intent): Request? {
                val flat = intent.getDoubleArrayExtra(EXTRA_POINTS) ?: return null
                if (flat.isEmpty() || flat.size % 2 != 0) return null
                val points = flat.toList().chunked(2).mapNotNull { (lat, lon) ->
                    runCatching { LatLng(lat, lon) }.getOrNull()
                }
                if (points.isEmpty()) return null
                return Request(
                    walker = RouteWalker(points),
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

        /** Probe on the first push and every tenth after it. */
        private const val PROBE_EVERY = 10L

        private const val DEFAULT_ACCURACY_M = 5f
        private const val TRACE_PUSHES = 3L

        private const val EXTRA_POINTS = "points"
        private const val EXTRA_SPEED_MPS = "speed"
        private const val EXTRA_ACCURACY_M = "accuracy"
        private const val EXTRA_SOURCE = "source"
        private const val EXTRA_LOOP = "loop"

        /** Must be called from a visible activity: `location` is a while-in-use foreground service type. */
        fun start(
            context: Context,
            points: List<LatLng>,
            source: MockSource,
            speedMps: Double = 0.0,
            accuracyM: Float = DEFAULT_ACCURACY_M,
            loopRoute: Boolean = false,
        ) {
            val intent = Intent(context, MockService::class.java)
                .putExtra(EXTRA_POINTS, points.flatMap { listOf(it.lat, it.lon) }.toDoubleArray())
                .putExtra(EXTRA_SPEED_MPS, speedMps)
                .putExtra(EXTRA_ACCURACY_M, accuracyM)
                .putExtra(EXTRA_SOURCE, source.name)
                .putExtra(EXTRA_LOOP, loopRoute)
            context.startForegroundService(intent)
        }

        /** Debug builds only (checked in onStartCommand): hold the push loop for a few seconds. */
        fun debugStall(context: Context) {
            context.startService(Intent(context, MockService::class.java).setAction(ACTION_DEBUG_STALL))
        }

        /** stopService, never a service intent: onDestroy does the whole teardown (see StopReceiver for why). */
        fun stop(context: Context) {
            context.stopService(Intent(context, MockService::class.java))
        }
    }
}
