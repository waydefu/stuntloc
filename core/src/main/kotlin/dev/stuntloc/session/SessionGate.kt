package dev.stuntloc.session

/**
 * Lets only the newest push session publish, and nothing publish once the service is stopping.
 *
 * A restart cancels the old loop, but cancellation is only seen at the next suspension point: the old loop can still
 * be inside a blocking binder call and then publish its state, report a failure or stop the service — on top of the
 * new session. Every publish goes through [ifCurrent], so a superseded or stopped session's output is dropped.
 */
class SessionGate {
    private var current = 0L
    private var stopped = false

    /** Starts a new session and supersedes every earlier one. */
    @Synchronized
    fun begin(): Long = ++current

    /** From here on no session publishes anything. */
    @Synchronized
    fun stop() {
        stopped = true
    }

    /** Runs [block] under the gate's lock only if [session] is still the newest and not stopped; returns whether it ran. */
    @Synchronized
    fun ifCurrent(session: Long, block: () -> Unit): Boolean {
        if (stopped || session != current) return false
        block()
        return true
    }
}
