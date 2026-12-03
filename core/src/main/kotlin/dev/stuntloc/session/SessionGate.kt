package dev.stuntloc.session

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Serializes push/probe resource operations and publishes against session switches and service teardown.
 *
 * A restart cancels the old loop, but cancellation is only seen at the next suspension point: the old loop can still
 * be inside a blocking binder call (push/verify/notify) when a new session starts or `onDestroy` tears down the
 * providers. Every resource operation and publish goes through [runIfCurrent] / [ifCurrent] under [operationLock],
 * while [stop] marks the gate stopped immediately under [stateLock] (rejecting any new work) and waits for any
 * in-flight operation to finish before running cleanup.
 */
class SessionGate {
    private val stateLock = Any()
    private val operationLock = ReentrantLock()

    private var current = 0L
    private var stopped = false

    /** Starts a new session and supersedes every earlier one. */
    fun begin(): Long = synchronized(stateLock) {
        ++current
    }

    /**
     * Marks the gate stopped immediately so no new operation or publish can start, waits for any in-flight
     * operation to finish, then runs [cleanup] under the operation lock.
     */
    fun <T> stop(cleanup: () -> T): T {
        synchronized(stateLock) {
            stopped = true
        }
        return operationLock.withLock {
            cleanup()
        }
    }

    /** From here on no session runs operations or publishes anything; waits for active operations to drain. */
    fun stop() {
        stop {}
    }

    /** Runs [block] under the gate's lock only if [session] is still the newest and not stopped; returns whether it ran. */
    fun ifCurrent(session: Long, block: () -> Unit): Boolean {
        if (!isCurrent(session)) return false
        return operationLock.withLock {
            if (!isCurrent(session)) return@withLock false
            block()
            true
        }
    }

    /**
     * Runs [block] under the gate's operation lock only if [session] is still the newest and not stopped.
     * Returns the block's result, or `null` if superseded or stopped.
     */
    fun <T> runIfCurrent(session: Long, block: () -> T): T? {
        if (!isCurrent(session)) return null
        return operationLock.withLock {
            if (!isCurrent(session)) return@withLock null
            block()
        }
    }

    /** Whether [stop] has been requested. Does not wait for an in-flight operation. */
    fun isStopped(): Boolean = synchronized(stateLock) { stopped }

    private fun isCurrent(session: Long): Boolean = synchronized(stateLock) {
        !stopped && session == current
    }
}
