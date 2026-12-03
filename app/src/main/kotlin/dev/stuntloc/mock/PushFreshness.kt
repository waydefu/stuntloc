package dev.stuntloc.mock

import java.util.Locale

enum class PushFreshness {
    Fresh,
    Stalled,
    Stale,
}

data class PushSnapshot(
    val uptimeSeconds: Long,
    val staleAgeSeconds: Long,
    val freshness: PushFreshness,
)

private const val STALLED_THRESHOLD_MS = 3_000L
private const val STALE_THRESHOLD_MS = 10_000L

fun evaluatePushFreshness(
    nowElapsedMs: Long,
    startedAtElapsedMs: Long,
    lastPushElapsedMs: Long,
): PushSnapshot {
    val uptimeMs = (nowElapsedMs - startedAtElapsedMs).coerceAtLeast(0L)
    val ageMs = (nowElapsedMs - lastPushElapsedMs).coerceAtLeast(0L)
    val freshness = when {
        ageMs < STALLED_THRESHOLD_MS -> PushFreshness.Fresh
        ageMs < STALE_THRESHOLD_MS -> PushFreshness.Stalled
        else -> PushFreshness.Stale
    }
    return PushSnapshot(
        uptimeSeconds = uptimeMs / 1_000L,
        staleAgeSeconds = ageMs / 1_000L,
        freshness = freshness,
    )
}

fun formatUptime(uptimeSeconds: Long): String {
    val s = uptimeSeconds.coerceAtLeast(0L)
    return String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60)
}

internal data class FreshnessBadge(
    val freshness: PushFreshness,
    val staleAgeSeconds: Long,
)

/**
 * Projects [PushSnapshot] onto only what status badges render, so 1s ticks during [PushFreshness.Fresh]
 * remain equal and do not trigger status recomposition.
 */
internal fun PushSnapshot.toFreshnessBadge(): FreshnessBadge =
    when (freshness) {
        PushFreshness.Fresh -> FreshnessBadge(PushFreshness.Fresh, 0L)
        PushFreshness.Stalled, PushFreshness.Stale -> FreshnessBadge(freshness, staleAgeSeconds)
    }
