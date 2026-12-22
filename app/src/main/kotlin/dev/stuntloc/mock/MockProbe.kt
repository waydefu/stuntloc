package dev.stuntloc.mock

import android.os.SystemClock
import android.util.Log
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.distanceMetres

/**
 * Answers the one question the API will not: did that push actually land?
 *
 * It has to be measured rather than inferred. A refused push may throw SecurityException, or it may return
 * normally and do nothing — AOSP checks the AppOps op with `if (!noteOp(...)) return;`. So the only honest test is
 * to push a known coordinate, read it back out of the system, and compare.
 *
 * The read-back also confirms the mock flag is set, which is a feature check, not a warning: if the flag were
 * missing, the whole point of this tool (testing your own anti-mock path) would be gone.
 */
class MockProbe(
    private val engine: MockEngine,
    private val clockNanos: () -> Long = SystemClock::elapsedRealtimeNanos,
) {

    sealed interface Result {
        /** The pushed coordinate came back, flagged as mock. */
        data object Verified : Result

        /** Nothing was read back (`lastKnown()` returned null); cause is unconfirmed (no grant or not yet written). */
        data object NoReadback : Result

        /** A location older than this push was read back; this push did not take effect (often missing mock-app grant). */
        data object StaleReadback : Result

        /** A fresh location was read back, but its coordinates do not match what was pushed. */
        data object PositionMismatch : Result

        /** The coordinate came back but without the mock flag. Should be impossible; worth knowing if it happens. */
        data object UnflaggedReadback : Result

        data class Error(val cause: Throwable) : Result
    }

    /**
     * Pushes [probePosition] (with [motion]) and checks it comes back.
     *
     * Note the side effect: this leaves [probePosition] as the device's position. Callers run it with the
     * coordinate they intend to push anyway, so the probe is the push rather than an extra one — a separate probe
     * coordinate would briefly teleport the device somewhere it was never asked to go.
     */
    fun verify(probePosition: LatLng, accuracyM: Float, motion: Motion = Motion()): Result {
        // Freshness, not just position. With a fixed point every push is the same coordinate, so a read-back of an
        // OLD push matches perfectly — on 2026-12-02 the probe kept saying "verified" for 16 minutes in which
        // nothing was pushed at all. The pushed Location carries elapsedRealtimeNanos = now, so a read-back older
        // than this moment cannot be the push we just made.
        val pushedAfter = clockNanos()

        val pushed = engine.push(probePosition, accuracyM, motion)
        pushed.exceptionOrNull()?.let { return Result.Error(it) }

        val readBack = engine.lastReadback().getOrElse { return Result.Error(it) } ?: run {
            Log.w(TAG, "no location read back after push")
            return Result.NoReadback
        }

        if (readBack.elapsedRealtimeNanos < pushedAfter) {
            Log.w(TAG, "read back a stale location (${readBack.elapsedRealtimeNanos} < $pushedAfter): push did not land")
            return Result.StaleReadback
        }

        val reported = runCatching { LatLng(readBack.lat, readBack.lon) }.getOrNull() ?: run {
            Log.w(
                TAG,
                "read back invalid coordinates (latFinite=${readBack.lat.isFinite()}, lonFinite=${readBack.lon.isFinite()})",
            )
            return Result.PositionMismatch
        }

        val distanceM = distanceMetres(probePosition, reported)
        if (distanceM > TOLERANCE_M) {
            val bucket = when {
                distanceM < 10.0 -> "<10m"
                distanceM <= 1_000.0 -> "10m-1km"
                else -> ">1km"
            }
            Log.w(TAG, "read back a different position (distance=$bucket)")
            return Result.PositionMismatch
        }

        // isMock() is API 31; isFromMockProvider() is deprecated from the same level. minSdk is 31.
        return if (readBack.isMock) Result.Verified else Result.UnflaggedReadback
    }

    private companion object {
        const val TAG = "MockProbe"

        /**
         * The push and the read-back are the same coordinate, so any real distance between them means the push did
         * not land. One metre is slack for the float round-trip through Location, not a positional tolerance.
         */
        const val TOLERANCE_M = 1.0
    }
}
