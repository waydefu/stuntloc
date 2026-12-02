package dev.stuntloc.ring

/**
 * Memory behind the 60-cell clock ring (DESIGN.md §6.11.2): for each wall-clock second the UI watched a running
 * pusher, whether the push count went up during it. Cell `i` holds the latest observed second `s` with
 * `s mod 60 == i`, so the ring always shows the last minute.
 *
 * Pure bookkeeping, no clock of its own: the caller passes the current epoch second, which keeps it testable.
 */
class PushRing {

    enum class Cell {
        /** Not watched in the last minute (app was in the background, or not running): a dim tick. */
        Unseen,

        /** Watched, no push, but not part of a ≥2 s silence — scheduling jitter, still a dim tick. */
        Quiet,

        /** A push was seen during this second: a lit tick. */
        Lit,

        /** Part of a run of ≥2 watched seconds without a push: drawn empty. */
        Gap,
    }

    private val seconds = LongArray(CELLS) { NEVER }
    private val pushed = BooleanArray(CELLS)

    /** A baseline already existed when this second began, so a push in it could not have been missed. */
    private val known = BooleanArray(CELLS)
    private var lastCount = -1L

    /** The UI is watching a running pusher during [epochSecond] and sees [pushCount]. Call at least once a second. */
    fun observe(epochSecond: Long, pushCount: Long) {
        val i = index(epochSecond)
        if (seconds[i] != epochSecond) {
            seconds[i] = epochSecond
            pushed[i] = false
            known[i] = lastCount >= 0
        }
        if (lastCount in 0 until pushCount) pushed[i] = true
        lastCount = pushCount
    }

    /** Watching stopped (paused, or the pusher stopped): the next count seen is a baseline, not a push. */
    fun pause() {
        lastCount = -1L
    }

    /** What to draw for cell [i] when [now] is the current (still open) second under the scan head. */
    fun cellAt(i: Int, now: Long): Cell {
        val s = seconds[i]
        if (!inWindow(s, now)) return Cell.Unseen
        if (pushed[i]) return Cell.Lit
        if (s == now || !known[i]) return Cell.Quiet
        return if (silent(s - 1, now) || silent(s + 1, now)) Cell.Gap else Cell.Quiet
    }

    /** A closed second that was watched and had no push. The open second never counts: it may still get one. */
    private fun silent(s: Long, now: Long): Boolean {
        if (s >= now || !inWindow(s, now)) return false
        val i = index(s)
        return seconds[i] == s && known[i] && !pushed[i]
    }

    private fun inWindow(s: Long, now: Long) = s != NEVER && s <= now && s > now - CELLS

    private fun index(s: Long) = Math.floorMod(s, CELLS.toLong()).toInt()

    companion object {
        const val CELLS = 60
        private const val NEVER = Long.MIN_VALUE
    }
}
