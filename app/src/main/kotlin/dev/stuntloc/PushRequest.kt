package dev.stuntloc

import dev.stuntloc.data.RequestedSettings
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsWriteStatus
import dev.stuntloc.data.withRequested
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.route.GpxTrack
import dev.stuntloc.ui.RouteStart

/** What the user last asked to push. Kept so a gate cleared later resumes THAT, not a default. */
internal data class PushRequest(
    val points: List<LatLng>,
    val source: MockSource,
    val speedMps: Double = 0.0,
    val loop: Boolean = false,
    /** File and track a route was started from, shown while it plays. */
    val label: String? = null,
    /**
     * Home's 開始: push the console's target. A push that waits at a gate takes the target again when it resumes, so
     * it is whatever the console shows then — a write that failed meanwhile, a retry that saved, a new pick (#53).
     */
    val followsTarget: Boolean = false,
    /** The track behind [points], for its elevations and times; routes only. */
    val track: GpxTrack? = null,
    /** Play [track] at the pace it was recorded instead of at [speedMps]. */
    val recordedPace: Boolean = false,
)

/** The route page's 沿路線推送. */
internal fun RouteStart.toPushRequest() = PushRequest(
    points = track.positions,
    source = MockSource.Route,
    speedMps = speedMps,
    loop = loop,
    label = label,
    track = track,
    recordedPace = recordedPace,
)

/**
 * The settings every screen shows and every push reads: the stored ones with what the user asked for on top
 * (issue #41). MainActivity hands exactly this to the console, so the tests below it check what is wired in.
 */
internal fun consoleSettings(stored: Settings?, requested: RequestedSettings, status: SettingsWriteStatus): Settings? =
    stored?.withRequested(requested, status)

/** Home's 開始 and the debug "start": push the target the console shows. */
internal fun startTargetRequest(settings: Settings) =
    PushRequest(listOf(settings.target), MockSource.Fixed, followsTarget = true)

/**
 * The push to make now: a target push uses the console's target at this moment ([current]); anything else, or no
 * settings yet, is pushed as asked.
 */
internal fun PushRequest.resolvedAgainst(current: Settings?): PushRequest =
    if (followsTarget && current != null) startTargetRequest(current) else this
