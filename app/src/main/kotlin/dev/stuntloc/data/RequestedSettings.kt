package dev.stuntloc.data

import dev.stuntloc.geo.LatLng

/** A value the user asked for and the token of the write carrying it to disk. */
data class Requested<T>(val value: T, val token: String)

/** The last value the user asked for, per field a push reads (issue #41). */
data class RequestedSettings(
    val target: Requested<LatLng>? = null,
    val speedKmh: Requested<Double>? = null,
    val loopRoute: Requested<Boolean>? = null,
)

/**
 * The settings every screen shows and every push uses. A value the user asked for counts from the moment its write
 * is submitted, not once the store has written it and its flow has re-emitted: before, 開始 right after 設為目標 (or a
 * route started right after a speed change) could push the old value while the screen showed the new one (issue #41).
 * A failed write falls back to the stored value, which is what the failure notice then names.
 */
fun Settings.withRequested(requested: RequestedSettings, status: SettingsWriteStatus): Settings = copy(
    target = requested.target.effective(target, status[SettingsField.Target]),
    speedKmh = requested.speedKmh.effective(speedKmh, status[SettingsField.Speed]),
    loopRoute = requested.loopRoute.effective(loopRoute, status[SettingsField.Loop]),
)

/** [value] while its own write is pending or saved; the stored value once it failed or another write replaced it. */
internal fun <T> Requested<T>?.effective(stored: T, write: SettingsWrite?): T =
    if (this != null && write?.token == token && write.phase != WritePhase.Failed) value else stored
