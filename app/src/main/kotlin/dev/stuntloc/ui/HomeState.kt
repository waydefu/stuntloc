package dev.stuntloc.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import dev.stuntloc.R
import dev.stuntloc.data.Settings
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.ScenarioKind
import dev.stuntloc.mock.MockState
import org.maplibre.compose.map.MapState

/** What the one key at the bottom of Home starts. */
internal enum class HomeTab(@param:StringRes val label: Int, val tag: String) {
    Point(R.string.tab_point, "tab_point"),
    Route(R.string.tab_route, "tab_route"),
    Fence(R.string.tab_fence, "tab_fence"),
}

/**
 * What Home is showing (DESIGN.md §6.13). Kept by the app shell, so a visit to the settings loses nothing, and saved with
 * the Activity: one point and a few words, never a route.
 */
@Stable
internal class HomeUi(tab: HomeTab = HomeTab.Point, pin: LatLng? = null, pinName: String = "", fence: ScenarioKind = ScenarioKind.Centre) {
    var tab by mutableStateOf(tab)

    /**
     * The point put under the crosshair and not started yet; null while that is the stored target. It becomes the target
     * when it is started, so looking around the map writes nothing and leaves nothing among the recent places.
     */
    var pin by mutableStateOf(pin)
        private set

    /** What [pin] was found by; empty for one dragged to. */
    var pinName by mutableStateOf(pinName)
        private set

    /** The test point 圍欄測試 starts with. */
    var fence by mutableStateOf(fence)

    /** 詳細 is open. */
    var details by mutableStateOf(false)
    var searching by mutableStateOf(false)

    /** Goes up when the map should go back to what the tab is about. */
    var recentre by mutableIntStateOf(0)
        private set

    /** The camera keeps the pushed position in the middle, until the user drags the map away from it. */
    var following by mutableStateOf(true)

    /** The name form of 定點, kept here so that turning the phone does not close it. */
    var naming by mutableStateOf<PlaceDraft?>(null)

    /** Goes up with every explicit choice, so that a throw of the map still gliding then no longer chooses anything. */
    var choices = 0
        private set

    /** The user moved the map since it was last put right, so a change of the sheet's height leaves it alone. */
    var touched by mutableStateOf(false)

    // What the camera was last set to and for which map: the next goal decides from it whether the zoom is kept.
    var goalMap: MapState? = null
    var lastGoal: CameraGoal? = null
    var lastRecentre = 0
    var lastArea: DpSize? = null

    fun point(settings: Settings): LatLng = pin ?: settings.target

    fun pinAt(point: LatLng, name: String) {
        pin = point
        pinName = name
    }

    /** [pin] has been handed over as the target: from now on Home shows the target, whatever becomes of its write. */
    fun dropPin() {
        pin = null
        pinName = ""
    }

    fun chose() {
        choices++
    }

    fun recentre() {
        chose()
        following = true
        touched = false
        recentre++
    }
}

@Composable
internal fun rememberHomeUi(): HomeUi = rememberSaveable(saver = HomeUiSaver) { HomeUi() }

private val HomeUiSaver = listSaver<HomeUi, Any?>(
    save = { listOf(it.tab.name, it.pin?.lat, it.pin?.lon, it.pinName, it.fence.name, it.details, it.naming?.position?.lat, it.naming?.position?.lon, it.naming?.name) },
    restore = { v ->
        HomeUi(
            tab = HomeTab.entries.firstOrNull { it.name == v[0] } ?: HomeTab.Point,
            pin = savedPoint(v[1], v[2]),
            pinName = v[3] as? String ?: "",
            fence = ScenarioKind.entries.firstOrNull { it.name == v[4] } ?: ScenarioKind.Centre,
        ).apply {
            details = v[5] as? Boolean ?: false
            naming = savedPoint(v[6], v[7])?.let { PlaceDraft(it, v[8] as? String ?: "") }
        }
    },
)

private fun savedPoint(lat: Any?, lon: Any?): LatLng? =
    if (lat is Double && lon is Double) runCatching { LatLng(lat, lon) }.getOrNull() else null

/**
 * [point] is under the crosshair now. While a push waits at a gate it becomes the target at once: that push takes the
 * target when the gate opens, and must take the one on screen.
 */
internal fun HomeUi.place(point: LatLng, name: String, state: MockState, settings: Settings, setTarget: (LatLng, String) -> String) {
    when {
        point == settings.target -> dropPin()
        state.gateLabelRes() != null -> {
            setTarget(point, name)
            dropPin()
        }
        else -> pinAt(point, name)
    }
}

/** A run is starting, going or stopping: Home shows it and hides everything that chooses the next one. */
internal fun MockState.isRun(): Boolean = this is MockState.Running || this is MockState.Starting || this is MockState.Stopping
