package dev.stuntloc.data

import android.content.Context
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class SettingsField { Notice, Target, Radius, MapStyle, Glow, Speed, Loop, Places }
enum class WritePhase { Pending, Saved, Failed }
data class SettingsWrite(val token: String, val phase: WritePhase)

data class SettingsWriteStatus(
    val writes: Map<SettingsField, SettingsWrite> = emptyMap(),
    val sessionId: String = "",
) {
    operator fun get(field: SettingsField): SettingsWrite? = writes[field]
    val failures: Set<SettingsField>
        get() = writes.filterValues { it.phase == WritePhase.Failed }.keys

    fun begin(field: SettingsField, token: String): SettingsWriteStatus =
        copy(writes = writes + (field to SettingsWrite(token, WritePhase.Pending)))

    fun complete(field: SettingsField, token: String, ok: Boolean): SettingsWriteStatus {
        if (this[field]?.token != token) return this
        return copy(writes = writes + (field to SettingsWrite(token, if (ok) WritePhase.Saved else WritePhase.Failed)))
    }
}

/** Process-owned serial writer. Only the newest queued value per field is needed, except for [SettingsField.Places]:
 * its writes are edits of a list, so one that is still queued runs before the next instead of being replaced.
 * A wake-up signal may conflate; the actual field requests are held separately.
 * No Activity or UI callback is retained.
 */
internal class SettingsWriter(private val scope: CoroutineScope) {
    private data class Request(val field: SettingsField, val token: String, val write: suspend () -> Result<Unit>)
    private val lock = Any()
    private val pending = linkedMapOf<SettingsField, Request>()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val sessionId = UUID.randomUUID().toString()
    private var nextSequence = 0L
    private val mutableStatus = MutableStateFlow(SettingsWriteStatus(sessionId = sessionId))
    val status: StateFlow<SettingsWriteStatus> = mutableStatus.asStateFlow()

    init {
        scope.launch {
            for (signal in wake) {
                while (true) {
                    val request = synchronized(lock) {
                        pending.keys.firstOrNull()?.let { pending.remove(it) }
                    } ?: break
                    val ok = try {
                        request.write().isSuccess
                    } catch (e: CancellationException) {
                        currentCoroutineContext().ensureActive()
                        false
                    } catch (e: Exception) {
                        false
                    }
                    synchronized(lock) {
                        mutableStatus.value = mutableStatus.value.complete(request.field, request.token, ok)
                    }
                }
            }
        }
    }

    fun submit(field: SettingsField, write: suspend () -> Result<Unit>): String = synchronized(lock) {
        val token = "$sessionId:${++nextSequence}"
        val queued = pending[field]?.write?.takeIf { field == SettingsField.Places }
        pending[field] = Request(field, token, if (queued == null) write else suspend {
            val before = queued()
            val now = write()
            if (before.isFailure) before else now
        })
        mutableStatus.value = mutableStatus.value.begin(field, token)
        wake.trySend(Unit).getOrThrow()
        token
    }
}

internal class SettingsSession private constructor(context: Context) {
    val store = SettingsStore(context.applicationContext)
    private val writer = SettingsWriter(CoroutineScope(SupervisorJob() + Dispatchers.IO))
    val status = writer.status

    fun submit(field: SettingsField, block: suspend SettingsStore.() -> Result<Unit>): String =
        writer.submit(field) { store.block() }

    companion object {
        private var instance: SettingsSession? = null
        @Synchronized
        fun get(context: Context): SettingsSession =
            instance ?: SettingsSession(context.applicationContext).also { instance = it }
    }
}

/** An earlier StateFlow observation may arrive after submit(). Only another process session
 * or a strictly newer request for this field invalidates a saved request token.
 */
internal fun isObsoleteWrite(token: String, sessionId: String, observed: SettingsWrite?): Boolean {
    if (token.substringBefore(':') != sessionId) return true
    val requested = token.substringAfter(':').toLongOrNull() ?: return true
    val observedSequence = observed?.token?.substringAfter(':')?.toLongOrNull() ?: return false
    return observedSequence > requested
}
