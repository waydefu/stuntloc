package dev.stuntloc.mock

import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.destination
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class MockProbeTest {

    private class StubHost(
        var onPush: (LatLng, Float, Double?) -> Unit = { _, _, _ -> },
        var onReadback: () -> Readback? = { null },
    ) : TestProviderHost {
        override fun isLocationEnabled(): Boolean = true
        override fun isMockLocationAllowed(): Boolean = true
        override fun addAndEnable(provider: String) = Unit
        override fun setLocation(provider: String, position: LatLng, accuracyM: Float, altitudeM: Double?) {
            onPush(position, accuracyM, altitudeM)
        }
        override fun lastReadback(): Readback? = onReadback()
        override fun disable(provider: String) = Unit
        override fun remove(provider: String) = Unit
    }

    private val probePos = LatLng(25.0330, 121.5654)

    @Test
    fun `STL-03 Verified when readback is fresh, within 1m, and flagged as mock`() {
        val nowNanos = 1_000_000_000L
        val host = StubHost(
            onReadback = {
                Readback(
                    lat = probePos.lat,
                    lon = probePos.lon,
                    elapsedRealtimeNanos = nowNanos,
                    isMock = true,
                )
            },
        )
        val probe = MockProbe(MockEngine(host), clockNanos = { nowNanos })

        assertEquals(MockProbe.Result.Verified, probe.verify(probePos, 5.0f))
    }

    @Test
    fun `STL-03 Verified allows tiny sub-metre float round-trip difference`() {
        val nowNanos = 1_000_000_000L
        val nearby = destination(probePos, bearingDeg = 90.0, metres = 0.5)
        val host = StubHost(
            onReadback = {
                Readback(
                    lat = nearby.lat,
                    lon = nearby.lon,
                    elapsedRealtimeNanos = nowNanos + 10,
                    isMock = true,
                )
            },
        )
        val probe = MockProbe(MockEngine(host), clockNanos = { nowNanos })

        assertEquals(MockProbe.Result.Verified, probe.verify(probePos, 5.0f))
    }

    @Test
    fun `STL-03 UnflaggedReadback when isMock is false even if coordinates and time match`() {
        val nowNanos = 1_000_000_000L
        val host = StubHost(
            onReadback = {
                Readback(
                    lat = probePos.lat,
                    lon = probePos.lon,
                    elapsedRealtimeNanos = nowNanos + 1,
                    isMock = false,
                )
            },
        )
        val probe = MockProbe(MockEngine(host), clockNanos = { nowNanos })

        assertEquals(MockProbe.Result.UnflaggedReadback, probe.verify(probePos, 5.0f))
    }

    @Test
    fun `STL-10 NoReadback when lastReadback returns null`() {
        val host = StubHost(onReadback = { null })
        val probe = MockProbe(MockEngine(host), clockNanos = { 1_000_000_000L })

        assertEquals(MockProbe.Result.NoReadback, probe.verify(probePos, 5.0f))
    }

    @Test
    fun `STL-10 StaleReadback when elapsedRealtimeNanos is older than push timestamp`() {
        val nowNanos = 1_000_000_000L
        val host = StubHost(
            onReadback = {
                Readback(
                    lat = probePos.lat,
                    lon = probePos.lon,
                    elapsedRealtimeNanos = nowNanos - 1,
                    isMock = true,
                )
            },
        )
        val probe = MockProbe(MockEngine(host), clockNanos = { nowNanos })

        assertEquals(MockProbe.Result.StaleReadback, probe.verify(probePos, 5.0f))
    }

    @Test
    fun `STL-10 PositionMismatch when readback coordinate is more than 1m away`() {
        val nowNanos = 1_000_000_000L
        val drifted = destination(probePos, bearingDeg = 45.0, metres = 5.0)
        val host = StubHost(
            onReadback = {
                Readback(
                    lat = drifted.lat,
                    lon = drifted.lon,
                    elapsedRealtimeNanos = nowNanos + 1,
                    isMock = true,
                )
            },
        )
        val probe = MockProbe(MockEngine(host), clockNanos = { nowNanos })

        assertEquals(MockProbe.Result.PositionMismatch, probe.verify(probePos, 5.0f))
    }

    @Test
    fun `STL-10 PositionMismatch when readback coordinate contains NaN or out-of-range values`() {
        val nowNanos = 1_000_000_000L
        val nanHost = StubHost(
            onReadback = {
                Readback(
                    lat = Double.NaN,
                    lon = probePos.lon,
                    elapsedRealtimeNanos = nowNanos + 1,
                    isMock = true,
                )
            },
        )
        assertEquals(
            MockProbe.Result.PositionMismatch,
            MockProbe(MockEngine(nanHost), clockNanos = { nowNanos }).verify(probePos, 5.0f),
        )

        val outOfRangeHost = StubHost(
            onReadback = {
                Readback(
                    lat = 91.0,
                    lon = probePos.lon,
                    elapsedRealtimeNanos = nowNanos + 1,
                    isMock = true,
                )
            },
        )
        assertEquals(
            MockProbe.Result.PositionMismatch,
            MockProbe(MockEngine(outOfRangeHost), clockNanos = { nowNanos }).verify(probePos, 5.0f),
        )
    }

    @Test
    fun `STL-10 Error when push throws SecurityException or unexpected exception`() {
        val cause = SecurityException("no mock grant")
        val host = StubHost(
            onPush = { _, _, _ -> throw cause },
            onReadback = { error("lastReadback must not be called after push failure") },
        )
        val probe = MockProbe(MockEngine(host), clockNanos = { 1_000_000_000L })

        val result = assertInstanceOf(MockProbe.Result.Error::class.java, probe.verify(probePos, 5.0f))
        assertSame(cause, result.cause)
    }

    @Test
    fun `STL-10 Error when lastReadback throws SecurityException or unexpected exception`() {
        val security = SecurityException("missing location permission")
        val host = StubHost(onReadback = { throw security })
        val probe = MockProbe(MockEngine(host), clockNanos = { 1_000_000_000L })

        val result = assertInstanceOf(MockProbe.Result.Error::class.java, probe.verify(probePos, 5.0f))
        assertSame(security, result.cause)

        val runtime = IllegalStateException("binder failure")
        host.onReadback = { throw runtime }
        val runtimeResult = assertInstanceOf(MockProbe.Result.Error::class.java, probe.verify(probePos, 5.0f))
        assertSame(runtime, runtimeResult.cause)
    }
}
