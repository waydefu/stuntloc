package dev.stuntloc.mock

import dev.stuntloc.geo.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the coordinate being pushed comes from. */
enum class MockSource { Fixed, Route, Joystick, Scenario }

sealed interface MockState {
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

    data class Failed(val reason: String, override val needsCleanup: Boolean = false) : MockState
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

    internal fun set(value: MockState) {
        _state.value = value
    }

    /**
     * Atomically transitions from a non-transitioning state into [MockState.Starting].
     * Rejects starts during a transition or while provider cleanup is still unconfirmed.
     */
    internal fun tryStart(): Boolean {
        while (true) {
            val current = _state.value
            if (current is MockState.Starting || current is MockState.Stopping || current.needsCleanup) return false
            if (_state.compareAndSet(current, MockState.Starting)) return true
        }
    }

    /**
     * Atomically transitions from [MockState.Starting] or [MockState.Running] into [MockState.Stopping].
     * Returns `true` if this call initiated the transition.
     */
    internal fun tryStop(): Boolean {
        while (true) {
            val current = _state.value
            if (current !is MockState.Starting && current !is MockState.Running) return false
            if (_state.compareAndSet(current, MockState.Stopping)) return true
        }
    }
}
