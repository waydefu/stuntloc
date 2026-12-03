package dev.stuntloc.mock

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.SystemClock
import android.util.Log
import dev.stuntloc.geo.LatLng

/** Outcome of attempting to disable and remove all registered mock location providers. */
sealed interface CleanupResult {
    /** Every target provider was removed or was confirmed not registered (`IllegalArgumentException`). */
    data object Cleaned : CleanupResult

    /** Removal could not be confirmed for one or more providers (e.g. `SecurityException` or unexpected error). */
    data class Failed(val failures: Map<String, Throwable>) : CleanupResult
}

/**
 * The only class that talks to [LocationManager]'s test-provider API.
 *
 * Every call here returns [Result] instead of throwing, because a refusal can arrive two different ways: the
 * documentation says SecurityException, while AOSP's implementation is
 * `if (!appOpsHelper.noteOp(OP_MOCK_LOCATION, identity)) return;` — a silent no-op. Neither a thrown exception nor
 * a clean return proves anything about whether the push landed. [MockProbe] is what answers that.
 *
 * `ACCESS_MOCK_LOCATION` is not declared in the manifest and cannot be: it is signature + @hide. The gate is the
 * AppOps op `android:mock_location`, granted by the user in Developer options or over adb with
 * `appops set dev.stuntloc android:mock_location allow`.
 */
class MockEngine(context: Context) {

    private val locationManager: LocationManager =
        context.getSystemService(LocationManager::class.java)

    /**
     * Both platform providers apps actually ask for by name. The fused provider that Google Maps reads is Play
     * services' own and is not a platform test provider — it blends these, which is why pushes have to keep
     * coming and why system Wi-Fi/cell positioning should be off while testing.
     */
    private val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
    )

    fun isLocationEnabled(): Boolean = locationManager.isLocationEnabled

    /**
     * Registers the test providers. Replaces any provider of the same name, so calling this twice is harmless.
     */
    fun start(): Result<Unit> = runCatching {
        for (provider in providers) {
            // The API 31 overload. The older ten-boolean one still exists but this is the one to build on.
            locationManager.addTestProvider(
                provider,
                ProviderProperties.Builder()
                    .setHasNetworkRequirement(provider == LocationManager.NETWORK_PROVIDER)
                    .setHasSatelliteRequirement(provider == LocationManager.GPS_PROVIDER)
                    .setHasCellRequirement(false)
                    .setHasMonetaryCost(false)
                    .setHasAltitudeSupport(true)
                    .setHasSpeedSupport(true)
                    .setHasBearingSupport(true)
                    .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                    .setAccuracy(ProviderProperties.ACCURACY_FINE)
                    .build(),
            )
            locationManager.setTestProviderEnabled(provider, true)
        }
    }.onFailure { Log.w(TAG, "start failed", it) }

    /**
     * Pushes one position.
     *
     * The [Location] must satisfy `Location.isComplete()` or the framework throws IllegalArgumentException —
     * provider, accuracy, time and elapsedRealtimeNanos are all required, and the AOSP check is literally
     * `checkArgument(location.isComplete(), "incomplete location object, missing timestamp or accuracy?")`.
     */
    fun push(position: LatLng, accuracyM: Float, altitudeM: Double? = null): Result<Unit> = runCatching {
        for (provider in providers) {
            locationManager.setTestProviderLocation(
                provider,
                buildLocation(provider, position, accuracyM, altitudeM),
            )
        }
    }.onFailure { Log.w(TAG, "push failed", it) }

    /** Last position the system holds for the GPS provider, used by [MockProbe] to read a push back. */
    fun lastKnown(): Result<Location?> = try {
        Result.success(locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER))
    } catch (e: SecurityException) {
        Log.w(TAG, "lastKnown failed", e)
        Result.failure(e)
    } catch (t: Throwable) {
        Log.w(TAG, "lastKnown failed", t)
        Result.failure(t)
    }

    /**
     * Removes the test providers.
     *
     * This must run on every exit path. Leaving a test provider registered freezes the device's GPS on the last
     * fake coordinate, so navigation and every other app keep reading it long after this app is gone — the worst
     * failure this tool can cause, and an invisible one.
     *
     * Always attempts removal, with no "did start succeed" guard: a start that failed on the second provider has
     * already registered the first, and a guard would skip exactly that one. An [IllegalArgumentException] means
     * the provider was not registered; any other failure (such as [SecurityException]) leaves cleanup unconfirmed
     * and is reported via [CleanupResult.Failed].
     */
    fun stop(): CleanupResult = removeLeftovers()

    /**
     * Removes test providers left by an earlier process of this app.
     *
     * `onDestroy` never runs when the process is killed (reinstall, force stop, low-memory kill), and the system
     * does not reliably clear test providers then: after a reinstall on 2026-12-03, `dumpsys location` still showed
     * `gps provider [mock]` owned by `dev.stuntloc`, holding every app's GPS on the last fake fix. Called from
     * `Application.onCreate`, where no push can be running yet in this process, so anything registered is residue.
     *
     * An [IllegalArgumentException] means the provider was not registered and counts as clean. Any other error
     * (including [SecurityException] when the mock-location grant is absent or revoked) is returned in
     * [CleanupResult.Failed] instead of assuming nothing was left behind.
     */
    fun removeLeftovers(): CleanupResult {
        val failures = linkedMapOf<String, Throwable>()
        for (provider in providers) {
            runCatching { locationManager.setTestProviderEnabled(provider, false) }
                .onFailure { error ->
                    if (error !is IllegalArgumentException) {
                        Log.w(TAG, "setTestProviderEnabled($provider, false) failed", error)
                    }
                }
            runCatching { locationManager.removeTestProvider(provider) }
                .onFailure { error ->
                    if (error !is IllegalArgumentException) {
                        Log.w(TAG, "removeTestProvider($provider) failed", error)
                        failures[provider] = error
                    }
                }
        }
        return if (failures.isEmpty()) CleanupResult.Cleaned else CleanupResult.Failed(failures)
    }

    private fun buildLocation(
        provider: String,
        position: LatLng,
        accuracyM: Float,
        altitudeM: Double?,
    ): Location = Location(provider).apply {
        latitude = position.lat
        longitude = position.lon
        accuracy = accuracyM
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        altitudeM?.let {
            altitude = it
            verticalAccuracyMeters = accuracyM
        }
        // Calling setMock(false) here would be pointless: MockLocationProvider copies this object and forces
        // setIsFromMockProvider(true) before delivering it. The flag is not ours to set, and that is the design.
    }

    private companion object {
        const val TAG = "MockEngine"
    }
}
