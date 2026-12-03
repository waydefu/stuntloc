package dev.stuntloc.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dev.stuntloc.geo.RouteWalker
import dev.stuntloc.route.GpxParser
import dev.stuntloc.route.GpxTrack
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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
    internal fun tryBeginImport(): Boolean {
        val prev = slot.get()
        if (prev.importing) return false
        val next = prev.copy(importing = true).normalized()
        slot.set(next)
        _state.value = next
        return true
    }

    @Synchronized
    internal fun finishImportSuccess(fileName: String, tracks: List<TrackSummary>) {
        val next = RouteDraftState(
            tracks = tracks,
            selectedIndex = if (tracks.isNotEmpty()) 0 else -1,
            loadedFileName = fileName,
            importError = null,
            importing = false,
        ).normalized()
        slot.set(next)
        _state.value = next
    }

    @Synchronized
    internal fun finishImportFailure(fileName: String, message: String) {
        val prev = slot.get()
        val next = prev.copy(
            importError = fileName to message,
            importing = false,
        ).normalized()
        slot.set(next)
        _state.value = next
    }

    fun importGpx(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        if (!tryBeginImport()) return
        scope.launch {
            var settled = false
            try {
                val fileName = resolveDisplayName(appContext, uri)
                val parsed = runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { GpxParser.parse(it) }
                        ?: Result.failure(IllegalStateException("cannot open file"))
                }.getOrElse { Result.failure(it) }
                val summaries = parsed.map { list ->
                    list.map { track -> TrackSummary(track, RouteWalker(track.positions).totalMetres) }
                }
                summaries.fold(
                    onSuccess = {
                        finishImportSuccess(fileName, it)
                        settled = true
                    },
                    onFailure = {
                        finishImportFailure(fileName, it.message ?: it.javaClass.simpleName)
                        settled = true
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: uri.toString()
                finishImportFailure(fallbackName, t.message ?: t.javaClass.simpleName)
                settled = true
            } finally {
                if (!settled) {
                    update { it.copy(importing = false) }
                }
            }
        }
    }

    @Synchronized
    fun clear() {
        val empty = RouteDraftState()
        slot.set(empty)
        _state.value = empty
    }

    internal fun clearForTest() = clear()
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
