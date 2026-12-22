package dev.stuntloc.mock

import dev.stuntloc.geo.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the coordinate being pushed comes from. */
enum class MockSource { Fixed, Route, Joystick, Scenario }

/**
 * The route the current run plays, as the service received it: its own points and settings, not the route page's
 * draft, which the user may change or replace while this one plays (issue #42). In memory only: a route can hold
 * 200k points, far past what a saved-instance Bundle may carry, and the run itself does not outlive the process.
 */
data class ActiveRoute(
    val points: List<LatLng>,
    /** File and track as the route page named them when it started the run; null if it had neither. */
    val label: String?,
    val speedMps: Double,
    val loop: Boolean,
    /** Played at the pace the file recorded; [speedMps] is then the average over the whole route. */
    val recordedPace: Boolean = false,
) {
    // Identity, not the points: StateFlow compares on every set, and two runs of the same file are still two runs.
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

sealed interface MockState {

    /**
     * Test providers may still be registered and could not be removed (issue #46). Starting is refused until a retry
     * of the cleanup succeeds, so a new run cannot hide the unresolved one.
     */
    val needsCleanup: Boolean get() = false

    /** Nothing is being pushed. */
    data object Idle : MockState

    /** Service start requested; waiting for foreground startup, provider registration and first push. */
    data object Starting : MockState

    /** No ACCESS_FINE_LOCATION yet. A `location` foreground service cannot even start without it. */
    data object NeedLocationPermission : MockState

    /** Location services are switched off system-wide. */
    data object NeedLocationEnabled : MockState

    /**
     * Not selected as the mock location app, i.e. the AppOps op is not allowed.
     *
     * Reported when `addTestProvider` / `push` throws [SecurityException] while `ACCESS_FINE_LOCATION` is held.
     * Note that AOSP can also silently ignore a push (`if (!noteOp(OP_MOCK_LOCATION, identity)) return;`) without
     * throwing, in which case [MockProbe] reports an honest readback failure ([MockProbe.Result.NoReadback] /
     * [MockProbe.Result.StaleReadback]) rather than claiming proof of an AppOps denial.
     */
    data object NeedDevOptionsSelection : MockState

    /**
     * Pushing.
     *
     * @property verified the probe read the pushed coordinate back and it matched. `false` means the pushes are
     *   going out but cannot be confirmed — an honest in-between that the UI shows as such instead of claiming
     *   success. A run that silently did nothing must not look fine.
     */
    data class Running(
        val current: LatLng,
        val source: MockSource,
        val accuracyM: Float,
        val verified: Boolean,
        val pushCount: Long,
        val startedAtElapsedMs: Long,
        val lastPushElapsedMs: Long = startedAtElapsedMs,
        /** Share of the current lap covered, 0..1; only when [source] is Route (a loop restarts it each lap). */
        val routeFraction: Float? = null,
        /** True once a non-looping route has reached its end and is holding the final point. */
        val routeCompleted: Boolean = false,
    ) : MockState

    /** Service teardown is draining in-flight pushes/probes and removing test providers. */
    data object Stopping : MockState

    /**
     * @property needsCleanup the push has stopped but removing the test providers was not confirmed, so the device's
     *   real location may not be back. The UI offers a cleanup retry instead of a new start.
     * @property cause the failure that ended the run before cleanup came up unconfirmed, kept so a retry can still
     *   show it; [reason] already includes it.
     */
    data class Failed(
        val reason: String,
        override val needsCleanup: Boolean = false,
        val cause: String? = null,
    ) : MockState
}

/**
 * The service-to-UI bridge.
 *
 * A singleton rather than injected state: there is exactly one mock provider on the device, so there is exactly
 * one of these, and a DI graph for one object would be ceremony. If this app ever grows a second writer, that
 * assumption is what breaks first.
 */
object MockStateHolder {
    private val _state = MutableStateFlow<MockState>(MockState.Idle)
    val state: StateFlow<MockState> = _state.asStateFlow()

    private val _cleanupConfirmedAtMs = MutableStateFlow(0L)

    /**
     * `elapsedRealtime` of the last cleanup retry that confirmed every provider removed, 0 if none. The home screen
     * shows a short confirmation from it: without one, the key that said 重試清理 silently became 開始 and a second
     * tap started a new push (seen on the device, 2026-12-15).
     */
    val cleanupConfirmedAtMs: StateFlow<Long> = _cleanupConfirmedAtMs.asStateFlow()

    internal fun noteCleanupConfirmed(elapsedMs: Long) {
        _cleanupConfirmedAtMs.value = elapsedMs
    }

    private val _activeRoute = MutableStateFlow<ActiveRoute?>(null)

    /**
     * The route the current run plays, or null. It belongs to the run: set by the service under the run's token, and
     * cleared whenever a start or stop supersedes that run or a state other than [MockState.Running] is published,
     * so it never outlives the run or shows beside another one.
     */
    val activeRoute: StateFlow<ActiveRoute?> = _activeRoute.asStateFlow()

    /** Records [route] for the run identified by [token]; `false` and nothing changed once that run is superseded. */
    internal fun publishRoute(token: Long, route: ActiveRoute?): Boolean = synchronized(lock) {
        if (token != run) return false
        _activeRoute.value = route
        true
    }

    /**
     * Guards [run] together with the transitions that advance it. Accepting a start or a stop and invalidating the
     * previous run's publishes must be one step: the service only learns of the request later (`onStartCommand` /
     * `onDestroy`), and until then its old loop is still current as far as its own SessionGate knows.
     */
    private val lock = Any()
    private var run = 0L

    /** Unconditional write for states that belong to no run (gates and failures raised by the activity, tests). */
    internal fun set(value: MockState) = synchronized(lock) {
        if (value !is MockState.Running) _activeRoute.value = null
        _state.value = value
    }

    /**
     * Atomically transitions from a non-transitioning state into [MockState.Starting] and supersedes the run that
     * was publishing until now. Returns `false` if [MockState.Starting] or [MockState.Stopping] is already in progress,
     * or while an earlier run's provider cleanup is unconfirmed ([MockState.needsCleanup]).
     */
    internal fun tryStart(): Boolean = synchronized(lock) {
        val current = _state.value
        if (current is MockState.Starting || current is MockState.Stopping || current.needsCleanup) return false
        run++
        _activeRoute.value = null
        _state.value = MockState.Starting
        true
    }

    /**
     * Atomically transitions from [MockState.Starting] or [MockState.Running] into [MockState.Stopping] and
     * supersedes the run that was publishing until now. Returns `true` if this call initiated the transition.
     */
    internal fun tryStop(): Boolean = synchronized(lock) {
        val current = _state.value
        if (current !is MockState.Starting && current !is MockState.Running) return false
        run++
        _activeRoute.value = null
        _state.value = MockState.Stopping
        true
    }

    /**
     * Called by the service when it takes up a start: returns the token its session publishes with.
     *
     * Normally the activity already moved to [MockState.Starting] through [tryStart] and this adopts that run. A
     * start that reaches the service any other way begins a run of its own here.
     *
     * That includes replacing [MockState.needsCleanup], which [tryStart] refuses: a start accepted while the old
     * service was still being destroyed can land after its unconfirmed cleanup was published. This is safe because
     * the obligation lives in the service's persistent cleanup marker, not in this state: if the new run is refused
     * at the AppOp check, its own teardown publishes the unconfirmed cleanup again; if it is granted, it registers the
     * same two providers and its stop removes them.
     */
    internal fun adoptRun(): Long = synchronized(lock) {
        if (_state.value !is MockState.Starting) {
            run++
            _activeRoute.value = null
            _state.value = MockState.Starting
        }
        run
    }

    /**
     * Publishes [value] on behalf of the run identified by [token]; returns `false` and changes nothing once a later
     * start or stop has been accepted. Every state a service session reports goes through here, so a superseded
     * loop can neither flash [MockState.Running] over [MockState.Starting] / [MockState.Stopping] nor report its
     * own failure over a request the user made afterwards.
     */
    internal fun publish(token: Long, value: MockState): Boolean = synchronized(lock) {
        if (token != run) return false
        if (value !is MockState.Running) _activeRoute.value = null
        _state.value = value
        true
    }
}
