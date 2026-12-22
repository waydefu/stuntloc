package dev.stuntloc.mock

import android.location.LocationManager
import dev.stuntloc.geo.LatLng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MockEngineTest {

    private class FakeTestProviderHost : TestProviderHost {
        var locationEnabled: Boolean = true

        /** AOSP returns from disable/remove without doing anything when OP_MOCK_LOCATION is denied. */
        var mockAllowed: Boolean = true
        val registered = linkedSetOf<String>()
        val enabled = linkedSetOf<String>()
        val pushed = mutableListOf<Triple<String, LatLng, Pair<Float, Motion>>>()
        val disabledCalls = mutableListOf<String>()
        val removedCalls = mutableListOf<String>()

        var addErrorByProvider: (String) -> Throwable? = { null }
        var setLocationErrorByProvider: (String) -> Throwable? = { null }
        var disableErrorByProvider: (String) -> Throwable? = { null }
        var removeErrorByProvider: (String) -> Throwable? = { null }
        var readbackProvider: () -> Readback? = { null }

        override fun isLocationEnabled(): Boolean = locationEnabled

        override fun isMockLocationAllowed(): Boolean = mockAllowed

        override fun addAndEnable(provider: String) {
            addErrorByProvider(provider)?.let { throw it }
            registered.add(provider)
            enabled.add(provider)
        }

        override fun setLocation(provider: String, position: LatLng, accuracyM: Float, motion: Motion) {
            setLocationErrorByProvider(provider)?.let { throw it }
            pushed.add(Triple(provider, position, accuracyM to motion))
        }

        override fun lastReadback(): Readback? = readbackProvider()

        override fun disable(provider: String) {
            disabledCalls.add(provider)
            disableErrorByProvider(provider)?.let { throw it }
            if (!mockAllowed) return
            if (provider !in registered) {
                throw IllegalArgumentException("Provider \"$provider\" unknown")
            }
            enabled.remove(provider)
        }

        override fun remove(provider: String) {
            removedCalls.add(provider)
            removeErrorByProvider(provider)?.let { throw it }
            if (!mockAllowed) return
            if (!registered.remove(provider)) {
                throw IllegalArgumentException("Provider \"$provider\" unknown")
            }
        }
    }

    @Test
    fun `start registers all providers and isLocationEnabled delegates to host`() {
        val host = FakeTestProviderHost().apply { locationEnabled = false }
        val engine = MockEngine(host)

        assertFalse(engine.isLocationEnabled())
        host.locationEnabled = true
        assertTrue(engine.isLocationEnabled())

        val result = engine.start()
        assertTrue(result.isSuccess)
        assertEquals(
            setOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER),
            host.registered,
        )
        assertEquals(host.registered, host.enabled)
    }

    @Test
    fun `STL-01 when second provider registration fails start fails and stop cleans first provider`() {
        val host = FakeTestProviderHost()
        val failure = SecurityException("network provider rejected")
        host.addErrorByProvider = { provider ->
            if (provider == LocationManager.NETWORK_PROVIDER) failure else null
        }
        val engine = MockEngine(host)

        val startResult = engine.start()

        assertTrue(startResult.isFailure)
        assertSame(failure, startResult.exceptionOrNull())
        assertEquals(setOf(LocationManager.GPS_PROVIDER), host.registered)

        val cleanup = engine.stop()
        assertEquals(CleanupResult.Cleaned, cleanup)
        assertTrue(host.registered.isEmpty())
        assertTrue(host.enabled.isEmpty())
        assertEquals(
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER),
            host.removedCalls,
        )
    }

    @Test
    fun `STL-04 push delivers to all providers and returns Result failure without swallowing exceptions`() {
        val host = FakeTestProviderHost()
        val engine = MockEngine(host)
        val point = LatLng(25.0330, 121.5654)

        val motion = Motion(speedMps = 1.5f, bearingDeg = 90f, altitudeM = 18.0)
        assertTrue(engine.push(point, 4.5f, motion).isSuccess)
        assertEquals(2, host.pushed.size)
        assertEquals(LocationManager.GPS_PROVIDER, host.pushed[0].first)
        assertEquals(point, host.pushed[0].second)
        assertEquals(4.5f to motion, host.pushed[0].third)
        assertEquals(LocationManager.NETWORK_PROVIDER, host.pushed[1].first)

        val thrown = SecurityException("mock location appops denied")
        host.setLocationErrorByProvider = { provider ->
            if (provider == LocationManager.NETWORK_PROVIDER) thrown else null
        }

        val failed = engine.push(point, 4.5f)
        assertTrue(failed.isFailure)
        assertSame(thrown, failed.exceptionOrNull())
    }

    @Test
    fun `STL-06 stop and removeLeftovers treat IllegalArgumentException as Cleaned`() {
        val host = FakeTestProviderHost()
        val engine = MockEngine(host)

        // Neither provider is registered, so FakeTestProviderHost throws IllegalArgumentException.
        assertEquals(CleanupResult.Cleaned, engine.removeLeftovers())
        assertEquals(CleanupResult.Cleaned, engine.stop())
    }

    @Test
    fun `STL-06 stop and removeLeftovers return Failed with per-provider errors on SecurityException or unexpected error`() {
        val host = FakeTestProviderHost()
        val gpsSecurity = SecurityException("gps remove denied")
        val networkUnexpected = IllegalStateException("unexpected state")
        host.disableErrorByProvider = { provider ->
            if (provider == LocationManager.GPS_PROVIDER) SecurityException("disable denied") else null
        }
        host.removeErrorByProvider = { provider ->
            when (provider) {
                LocationManager.GPS_PROVIDER -> gpsSecurity
                LocationManager.NETWORK_PROVIDER -> networkUnexpected
                else -> null
            }
        }
        val engine = MockEngine(host)

        val leftoverResult = engine.removeLeftovers()
        val failed = assertInstanceOf(CleanupResult.Failed::class.java, leftoverResult)
        assertEquals(2, failed.failures.size)
        assertSame(gpsSecurity, failed.failures[LocationManager.GPS_PROVIDER])
        assertSame(networkUnexpected, failed.failures[LocationManager.NETWORK_PROVIDER])
        // A disable failure must not skip remove() for that provider.
        assertEquals(
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER),
            host.removedCalls,
        )

        val stopResult = engine.stop()
        val stopFailed = assertInstanceOf(CleanupResult.Failed::class.java, stopResult)
        assertSame(gpsSecurity, stopFailed.failures[LocationManager.GPS_PROVIDER])
        assertSame(networkUnexpected, stopFailed.failures[LocationManager.NETWORK_PROVIDER])
    }

    @Test
    fun `STL-06 CleanupResult Failed only includes providers whose removal failed with non-IAE`() {
        val host = FakeTestProviderHost()
        val gpsSecurity = SecurityException("gps remove denied")
        host.removeErrorByProvider = { provider ->
            if (provider == LocationManager.GPS_PROVIDER) gpsSecurity else null
        }
        val engine = MockEngine(host)

        // NETWORK_PROVIDER is unregistered -> IllegalArgumentException -> ignored.
        val result = engine.stop()
        val failed = assertInstanceOf(CleanupResult.Failed::class.java, result)
        assertEquals(setOf(LocationManager.GPS_PROVIDER), failed.failures.keys)
        assertSame(gpsSecurity, failed.failures[LocationManager.GPS_PROVIDER])
    }

    @Test
    fun `lastReadback returns success value or failure on SecurityException and Throwable`() {
        val host = FakeTestProviderHost()
        val engine = MockEngine(host)

        assertNull(engine.lastReadback().getOrThrow())

        val expected = Readback(lat = 25.0330, lon = 121.5654, elapsedRealtimeNanos = 123L, isMock = true)
        host.readbackProvider = { expected }
        assertEquals(expected, engine.lastReadback().getOrThrow())

        val sec = SecurityException("denied")
        host.readbackProvider = { throw sec }
        val secResult = engine.lastReadback()
        assertTrue(secResult.isFailure)
        assertSame(sec, secResult.exceptionOrNull())

        val unexpected = IllegalStateException("broken")
        host.readbackProvider = { throw unexpected }
        val unexpectedResult = engine.lastReadback()
        assertTrue(unexpectedResult.isFailure)
        assertSame(unexpected, unexpectedResult.exceptionOrNull())
    }

    @Test
    fun `issue 46 revoking the mock-location AppOp mid-run leaves cleanup unconfirmed, not Cleaned`() {
        val host = FakeTestProviderHost()
        val engine = MockEngine(host)
        assertTrue(engine.start().isSuccess)

        // Revoked while running: disable/remove now return normally but change nothing.
        host.mockAllowed = false
        val failed = assertInstanceOf(CleanupResult.Failed::class.java, engine.stop())

        assertEquals(setOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER), failed.failures.keys)
        assertTrue(failed.failures.values.all { it is SecurityException })
        // Removal is still attempted for every provider.
        assertEquals(listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER), host.removedCalls)
        assertEquals(setOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER), host.registered)

        // Once the grant is restored a retry removes both providers.
        host.mockAllowed = true
        assertEquals(CleanupResult.Cleaned, engine.stop())
        assertTrue(host.registered.isEmpty())
    }

    @Test
    fun `issue 46 an explicit removal error is kept over the AppOp finding`() {
        val host = FakeTestProviderHost()
        val gpsError = IllegalStateException("binder died")
        host.removeErrorByProvider = { if (it == LocationManager.GPS_PROVIDER) gpsError else null }
        host.mockAllowed = false
        val failed = assertInstanceOf(CleanupResult.Failed::class.java, MockEngine(host).stop())
        assertSame(gpsError, failed.failures[LocationManager.GPS_PROVIDER])
        assertInstanceOf(SecurityException::class.java, failed.failures[LocationManager.NETWORK_PROVIDER])
    }
}
