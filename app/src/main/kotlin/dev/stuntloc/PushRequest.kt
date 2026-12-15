package dev.stuntloc

import dev.stuntloc.data.RequestedSettings
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsWriteStatus
import dev.stuntloc.data.withRequested
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource

/** What the user last asked to push. Kept so a gate cleared later resumes THAT, not a default. */
internal data class PushRequest(
    val points: List<LatLng>,
    val source: MockSource,
    val speedMps: Double = 0.0,
    val loop: Boolean = false,
    /** File and track a route was started from, shown while it plays. */
    val label: String? = null,
)

/**
 * The settings every screen shows and every push reads: the stored ones with what the user asked for on top
 * (issue #41). MainActivity hands exactly this to the console, so the tests below it check what is wired in.
 */
internal fun consoleSettings(stored: Settings?, requested: RequestedSettings, status: SettingsWriteStatus): Settings? =
    stored?.withRequested(requested, status)

/** Home's 開始 and the debug "start": push the target the console shows. */
internal fun startTargetRequest(settings: Settings) = PushRequest(listOf(settings.target), MockSource.Fixed)

/**
 * A target write failed while a push of that target waits at a gate: the notice then says the next push uses the
 * stored target, so the waiting push does too, instead of resuming the value that did not save (issue #53).
 */
internal fun PushRequest.afterTargetWriteFailed(failed: LatLng, stored: LatLng): PushRequest =
    if (source == MockSource.Fixed && points == listOf(failed)) copy(points = listOf(stored)) else this
