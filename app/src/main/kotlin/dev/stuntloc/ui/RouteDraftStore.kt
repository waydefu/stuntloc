package dev.stuntloc.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dev.stuntloc.data.runBoundedBlocking
import dev.stuntloc.data.BlockingWorkerBusyException
import dev.stuntloc.geo.RouteWalker
import dev.stuntloc.route.GpxParser
import dev.stuntloc.route.GpxTrack
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Precomputed summary so TrackRow never constructs a RouteWalker during Composition. */
internal data class TrackSummary(
    val track: GpxTrack,
    val metres: Double,
    /** How long the recording took, or null when its times cannot be replayed. */
    val recordedMs: Long? = null,
)

/**
 * Immutable in-process draft state for the Route screen (STL-31).
 *
 * Kept out of Android's saved-instance Bundle because GPX tracks can hold up to 200k points.
 */
internal data class RouteDraftState(
    val tracks: List<TrackSummary> = emptyList(),
    val selectedIndex: Int = -1,
    val loadedFileName: String? = null,
    val importError: Pair<String, String>? = null,
    val importing: Boolean = false,
    /** Play a track that has usable times at the pace it was recorded. Kept with the draft: it is about these files. */
    val recordedPace: Boolean = false,
) {
    internal fun normalized(): RouteDraftState {
        val snapshot = tracks.toList()
        val normalizedIndex = when {
            snapshot.isEmpty() -> -1
            selectedIndex in snapshot.indices -> selectedIndex
            else -> -1
        }
        return copy(tracks = snapshot, selectedIndex = normalizedIndex)
    }
}

/**
 * Bounded single-slot in-process store for imported GPX routes.
 *
 * Preserves tracks, selection, and in-flight GPX imports across tab switches and Activity config-change
 * recreation while avoiding Parcel/Bundle size limits and retaining only `applicationContext`.
 */
internal object RouteDraftStore {
    private val slot = AtomicReference(RouteDraftState())
    private val _state = MutableStateFlow(slot.get())
    val state: StateFlow<RouteDraftState> = _state.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // A provider may ignore thread interruption. Keep the number of such workers bounded
    // even when a cancelled or timed-out request no longer owns the UI.
    private val importPermits = Semaphore(2)
    private val importExecutor by lazy {
        Executors.newFixedThreadPool(2) { task ->
            Thread(task, "stuntloc-gpx-import").apply { isDaemon = true }
        }
    }
    private var generation = 0L
    private var importJob: Job? = null

    fun get(): RouteDraftState = slot.get()

    @Synchronized
    fun set(value: RouteDraftState) {
        val normalized = value.normalized()
        slot.set(normalized)
        _state.value = normalized
    }

    @Synchronized
    fun update(transform: (RouteDraftState) -> RouteDraftState): RouteDraftState {
        val normalized = transform(slot.get()).normalized()
        slot.set(normalized)
        _state.value = normalized
        return normalized
    }

    @Synchronized
    internal fun tryBeginImport(): Long? {
        val prev = slot.get()
        if (prev.importing) return null
        generation += 1L
        val next = prev.copy(importing = true, importError = null).normalized()
        slot.set(next)
        _state.value = next
        return generation
    }

    @Synchronized
    internal fun finishImportSuccess(token: Long, fileName: String, tracks: List<TrackSummary>) {
        if (token != generation || !slot.get().importing) return
        importJob = null
        val next = RouteDraftState(
            tracks = tracks,
            selectedIndex = if (tracks.isNotEmpty()) 0 else -1,
            loadedFileName = fileName,
            importError = null,
            importing = false,
            recordedPace = slot.get().recordedPace,
        ).normalized()
        slot.set(next)
        _state.value = next
    }

    @Synchronized
    internal fun finishImportFailure(token: Long, fileName: String, message: String) {
        if (token != generation || !slot.get().importing) return
        importJob = null
        val prev = slot.get()
        val next = prev.copy(
            importError = fileName to message,
            importing = false,
        ).normalized()
        slot.set(next)
        _state.value = next
    }

    @Synchronized
    fun cancelImport() {
        generation += 1L
        importJob?.cancel()
        importJob = null
        update { it.copy(importing = false) }
    }

    fun importGpx(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "GPX"
        importDraft(fallbackName) {
            val fileName = resolveDisplayName(appContext, uri)
            val parsed = appContext.contentResolver.openInputStream(uri)?.use { GpxParser.parse(it) }
                ?: Result.failure(IllegalStateException("無法開啟檔案"))
            val summaries = parsed.map { list ->
                list.map { track -> TrackSummary(track, RouteWalker(track.positions).totalMetres, track.recordedMillis()) }
            }
            fileName to summaries
        }
    }

    /** Shared entry point for platform import and deterministic JVM provider simulations. */
    @Synchronized
    internal fun importDraft(
        fallbackName: String,
        timeoutMs: Long = 60_000L,
        load: () -> Pair<String, Result<List<TrackSummary>>>,
    ) {
        val token = tryBeginImport() ?: return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = withTimeoutOrNull(timeoutMs) {
                    runBoundedBlocking(executor = importExecutor, permits = importPermits, block = load)
                }
                if (result == null) {
                    finishImportFailure(token, fallbackName, "匯入逾時，請重試")
                } else {
                    val (fileName, summaries) = result
                    summaries.fold(
                        onSuccess = { finishImportSuccess(token, fileName, it) },
                        onFailure = { finishImportFailure(token, fileName, it.message ?: it.javaClass.simpleName) },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The worker pool can remain busy if a provider ignores interruption.
                val message = if (e is BlockingWorkerBusyException) "匯入資源忙碌，請稍後重試"
                    else e.message ?: e.javaClass.simpleName
                finishImportFailure(token, fallbackName, message)
            } finally {
                synchronized(this@RouteDraftStore) {
                    if (token == generation && slot.get().importing) {
                        importJob = null
                        update { it.copy(importing = false) }
                    }
                }
            }
        }
        importJob = job
        job.start()
    }

    @Synchronized
    fun clear() {
        cancelImport()
        val empty = RouteDraftState()
        slot.set(empty)
        _state.value = empty
    }

    internal fun clearForTest() = clear()

    internal fun availableImportPermitsForTest(): Int = importPermits.availablePermits()
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    cursor.getString(idx)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
                }
            }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: uri.toString()
}

/**
 * Returns the file name to warn about when [RouteDraftStore] is empty after process death while
 * `rememberSaveable` still remembers a previously imported route file.
 */
internal fun clearedAfterProcessDeathFile(
    lastImportedRouteFile: String?,
    draft: RouteDraftState,
): String? =
    lastImportedRouteFile?.takeIf {
        it.isNotBlank() && draft.tracks.isEmpty() && draft.loadedFileName == null
    }
