package dev.stuntloc.mock

import dev.stuntloc.geo.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the coordinate being pushed comes from. */
enum class MockSource { Fixed, Route, Joystick, Scenario }

sealed interface MockState {

    /** Nothing is being pushed. */
    data object Idle : MockState

    /** No ACCESS_FINE_LOCATION yet. A `location` foreground service cannot even start without it. */
    data object NeedLocationPermission : MockState

    /** Location services are switched off system-wide. */
    data object NeedLocationEnabled : MockState

    /**
     * Not selected as the mock location app, i.e. the AppOps op is not allowed.
     *
     * This is reported from [MockProbe], never from catching an exception: AOSP's implementation is
     * `if (!noteOp(OP_MOCK_LOCATION, identity)) return;`, so a refusal can arrive as a silent no-op rather than a
     * SecurityException. Trusting try/catch here would show "running" while nothing was being pushed.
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
        /** Share of the current lap covered, 0..1; only when [source] is Route (a loop restarts it each lap). */
        val routeFraction: Float? = null,
    ) : MockState

    data class Failed(val reason: String) : MockState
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
}
