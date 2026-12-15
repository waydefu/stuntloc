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

/** True while the field's latest write is this request's and it failed: what a retry resubmits. */
internal fun <T> Requested<T>?.failed(write: SettingsWrite?): Boolean =
    this != null && write?.token == token && write.phase == WritePhase.Failed

/**
 * The fields a retry can resubmit: those whose latest write is one the user asked for here and failed. A failure
 * this Activity has no request for (recreated without saved state while the process lived on, issue #53) is not
 * retryable; the notice offers another way to fix it instead of a retry that would do nothing.
 */
fun RequestedSettings.retryable(status: SettingsWriteStatus): Set<SettingsField> = buildSet {
    if (target.failed(status[SettingsField.Target])) add(SettingsField.Target)
    if (speedKmh.failed(status[SettingsField.Speed])) add(SettingsField.Speed)
    if (loopRoute.failed(status[SettingsField.Loop])) add(SettingsField.Loop)
}

/**
 * Flat form for `rememberSaveable`: a recreated Activity in the same process sees the same write status, so the
 * request must survive with it. After process death the tokens' session no longer matches, and the stored values
 * count, as they should.
 */
fun RequestedSettings.toSaved(): List<Any?> = listOf(
    target?.value?.lat, target?.value?.lon, target?.token,
    speedKmh?.value, speedKmh?.token,
    loopRoute?.value, loopRoute?.token,
)

fun requestedFromSaved(saved: List<Any?>): RequestedSettings {
    if (saved.size != 7) return RequestedSettings()
    val lat = saved[0] as? Double
    val lon = saved[1] as? Double
    val targetToken = saved[2] as? String
    val target = if (lat != null && lon != null && targetToken != null) {
        runCatching { Requested(LatLng(lat, lon), targetToken) }.getOrNull()
    } else {
        null
    }
    val speed = (saved[3] as? Double)?.let { v -> (saved[4] as? String)?.let { Requested(v, it) } }
    val loop = (saved[5] as? Boolean)?.let { v -> (saved[6] as? String)?.let { Requested(v, it) } }
    return RequestedSettings(target, speed, loop)
}

/** [value] while its own write is pending or saved; the stored value once it failed or another write replaced it. */
internal fun <T> Requested<T>?.effective(stored: T, write: SettingsWrite?): T =
    if (this != null && write?.token == token && write.phase != WritePhase.Failed) value else stored
