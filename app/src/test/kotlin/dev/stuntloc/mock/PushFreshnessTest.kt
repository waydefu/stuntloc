package dev.stuntloc.mock

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PushFreshnessTest {

    @Test
    fun `freshness thresholds at 0ms 2999ms 3000ms 9999ms and 10000ms`() {
        val started = 10_000L
        val lastPush = 20_000L

        val atZero = evaluatePushFreshness(nowElapsedMs = 20_000L, startedAtElapsedMs = started, lastPushElapsedMs = lastPush)
        assertEquals(PushFreshness.Fresh, atZero.freshness)
        assertEquals(0L, atZero.staleAgeSeconds)
        assertEquals(10L, atZero.uptimeSeconds)

        val beforeStalled = evaluatePushFreshness(nowElapsedMs = 22_999L, startedAtElapsedMs = started, lastPushElapsedMs = lastPush)
        assertEquals(PushFreshness.Fresh, beforeStalled.freshness)
        assertEquals(2L, beforeStalled.staleAgeSeconds)

        val atStalled = evaluatePushFreshness(nowElapsedMs = 23_000L, startedAtElapsedMs = started, lastPushElapsedMs = lastPush)
        assertEquals(PushFreshness.Stalled, atStalled.freshness)
        assertEquals(3L, atStalled.staleAgeSeconds)

        val beforeStale = evaluatePushFreshness(nowElapsedMs = 29_999L, startedAtElapsedMs = started, lastPushElapsedMs = lastPush)
        assertEquals(PushFreshness.Stalled, beforeStale.freshness)
        assertEquals(9L, beforeStale.staleAgeSeconds)

        val atStale = evaluatePushFreshness(nowElapsedMs = 30_000L, startedAtElapsedMs = started, lastPushElapsedMs = lastPush)
        assertEquals(PushFreshness.Stale, atStale.freshness)
        assertEquals(10L, atStale.staleAgeSeconds)
        assertEquals(20L, atStale.uptimeSeconds)
    }

    @Test
    fun `negative clock skew is clamped to zero`() {
        val snapshot = evaluatePushFreshness(
            nowElapsedMs = 5_000L,
            startedAtElapsedMs = 10_000L,
            lastPushElapsedMs = 12_000L,
        )
        assertEquals(PushFreshness.Fresh, snapshot.freshness)
        assertEquals(0L, snapshot.staleAgeSeconds)
        assertEquals(0L, snapshot.uptimeSeconds)
    }

    @Test
    fun `formatUptime formats zero seconds minutes and clamps negatives`() {
        assertEquals("00:00", formatUptime(-5L))
        assertEquals("00:00", formatUptime(0L))
        assertEquals("00:59", formatUptime(59L))
        assertEquals("01:05", formatUptime(65L))
        assertEquals("65:30", formatUptime(3_930L))
    }

    @Test
    fun `toFreshnessBadge collapses Fresh ages to zero and preserves Stalled and Stale ages`() {
        val fresh1 = PushSnapshot(uptimeSeconds = 5L, staleAgeSeconds = 1L, freshness = PushFreshness.Fresh).toFreshnessBadge()
        val fresh2 = PushSnapshot(uptimeSeconds = 6L, staleAgeSeconds = 2L, freshness = PushFreshness.Fresh).toFreshnessBadge()
        assertEquals(fresh1, fresh2)
        assertEquals(0L, fresh1.staleAgeSeconds)

        val stalled = PushSnapshot(uptimeSeconds = 10L, staleAgeSeconds = 4L, freshness = PushFreshness.Stalled).toFreshnessBadge()
        assertEquals(FreshnessBadge(PushFreshness.Stalled, 4L), stalled)

        val stale = PushSnapshot(uptimeSeconds = 20L, staleAgeSeconds = 12L, freshness = PushFreshness.Stale).toFreshnessBadge()
        assertEquals(FreshnessBadge(PushFreshness.Stale, 12L), stale)
    }
}
