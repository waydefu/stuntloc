package dev.stuntloc.ui

import dev.stuntloc.geo.LatLng
import dev.stuntloc.route.GpxPoint
import dev.stuntloc.route.GpxTrack
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RouteDraftStoreTest {

    private fun track(name: String, count: Int = 2): TrackSummary {
        val points = List(count) { i -> GpxPoint(LatLng(25.0 + i * 0.001, 121.0 + i * 0.001)) }
        return TrackSummary(GpxTrack(name = name, points = points), metres = 100.0 * count)
    }

    @AfterEach
    fun tearDown() {
        RouteDraftStore.clearForTest()
    }

    @Test
    fun `set stores snapshot and normalizes out-of-range selection`() {
        val tracks = mutableListOf(track("A"), track("B"))
        RouteDraftStore.set(
            RouteDraftState(
                tracks = tracks,
                selectedIndex = 1,
                loadedFileName = "route.gpx",
                importError = null,
            ),
        )
        tracks.clear()

        val stored = RouteDraftStore.get()
        assertEquals(2, stored.tracks.size)
        assertEquals(1, stored.selectedIndex)
        assertEquals("route.gpx", stored.loadedFileName)
        assertEquals(stored, RouteDraftStore.state.value)

        RouteDraftStore.set(RouteDraftState(tracks = listOf(track("Only")), selectedIndex = 9))
        assertEquals(-1, RouteDraftStore.get().selectedIndex)
    }

    @Test
    fun `update modifies selection and bounded overwrite replaces previous tracks`() {
        val first = listOf(track("First-1"), track("First-2"))
        RouteDraftStore.set(RouteDraftState(tracks = first, selectedIndex = 0, loadedFileName = "first.gpx"))

        RouteDraftStore.update { it.copy(selectedIndex = 1) }
        assertEquals(1, RouteDraftStore.get().selectedIndex)

        val second = listOf(track("Second-1"))
        RouteDraftStore.set(RouteDraftState(tracks = second, selectedIndex = 0, loadedFileName = "second.gpx"))
        val current = RouteDraftStore.get()
        assertEquals(1, current.tracks.size)
        assertEquals("Second-1", current.tracks.single().track.name)
        assertEquals("second.gpx", current.loadedFileName)
    }

    @Test
    fun `clear resets draft store to empty defaults`() {
        RouteDraftStore.set(
            RouteDraftState(
                tracks = listOf(track("A")),
                selectedIndex = 0,
                loadedFileName = "a.gpx",
                importError = "bad.gpx" to "parse error",
            ),
        )
        RouteDraftStore.clear()
        assertEquals(RouteDraftState(), RouteDraftStore.get())
        assertEquals(RouteDraftState(), RouteDraftStore.state.value)
    }

    @Test
    fun `clearedAfterProcessDeathFile triggers only when store is empty and remembered file exists`() {
        val emptyDraft = RouteDraftState()
        assertEquals("taipei.gpx", clearedAfterProcessDeathFile("taipei.gpx", emptyDraft))
        assertNull(clearedAfterProcessDeathFile(null, emptyDraft))
        assertNull(clearedAfterProcessDeathFile("   ", emptyDraft))

        val loadedEmptyGpx = RouteDraftState(tracks = emptyList(), loadedFileName = "empty.gpx")
        assertNull(clearedAfterProcessDeathFile("taipei.gpx", loadedEmptyGpx))

        val populatedDraft = RouteDraftState(
            tracks = listOf(track("A")),
            selectedIndex = 0,
            loadedFileName = "taipei.gpx",
        )
        assertNull(clearedAfterProcessDeathFile("taipei.gpx", populatedDraft))
    }

    @Test
    fun `tryBeginImport enforces single-flight and finish transitions clear importing`() {
        val prior = listOf(track("Existing"))
        RouteDraftStore.set(RouteDraftState(tracks = prior, selectedIndex = 0, loadedFileName = "existing.gpx"))

        val firstToken = requireNotNull(RouteDraftStore.tryBeginImport())
        assertTrue(RouteDraftStore.get().importing)
        assertNull(RouteDraftStore.tryBeginImport())

        // Failed import keeps prior tracks intact while clearing importing.
        RouteDraftStore.finishImportFailure(firstToken, "broken.gpx", "invalid XML")
        val afterFail = RouteDraftStore.get()
        assertFalse(afterFail.importing)
        assertEquals(1, afterFail.tracks.size)
        assertEquals("existing.gpx", afterFail.loadedFileName)
        assertEquals("broken.gpx" to "invalid XML", afterFail.importError)

        // New import can now start and succeed.
        val secondToken = requireNotNull(RouteDraftStore.tryBeginImport())
        RouteDraftStore.finishImportSuccess(secondToken, "fresh.gpx", listOf(track("Fresh-1"), track("Fresh-2")))
        val afterSuccess = RouteDraftStore.get()
        assertFalse(afterSuccess.importing)
        assertEquals(2, afterSuccess.tracks.size)
        assertEquals(0, afterSuccess.selectedIndex)
        assertEquals("fresh.gpx", afterSuccess.loadedFileName)
        assertNull(afterSuccess.importError)
    }

    @Test
    fun `cancelled import cannot replace a newer draft or clear its busy state`() {
        val old = requireNotNull(RouteDraftStore.tryBeginImport())
        RouteDraftStore.cancelImport()
        assertFalse(RouteDraftStore.get().importing)
        val current = requireNotNull(RouteDraftStore.tryBeginImport())
        RouteDraftStore.finishImportSuccess(old, "stale.gpx", listOf(track("Stale")))
        RouteDraftStore.finishImportFailure(old, "stale.gpx", "late error")
        assertTrue(RouteDraftStore.get().importing)
        assertNull(RouteDraftStore.get().loadedFileName)
        RouteDraftStore.finishImportSuccess(current, "fresh.gpx", listOf(track("Fresh")))
        assertFalse(RouteDraftStore.get().importing)
        assertEquals("fresh.gpx", RouteDraftStore.get().loadedFileName)
    }

    @Test
    fun `timed out and cancelled providers retain permits until exit then allow recovery`(): Unit = runBlocking {
        val release = CountDownLatch(1)
        val firstEntered = CompletableDeferred<Unit>()
        val secondEntered = CompletableDeferred<Unit>()
        fun blockingLoad(entered: CompletableDeferred<Unit>): Pair<String, Result<List<TrackSummary>>> {
            entered.complete(Unit)
            while (release.count > 0L) {
                try {
                    release.await()
                } catch (_: InterruptedException) {
                    // Simulate a document provider that ignores thread interruption.
                }
            }
            return "stale.gpx" to Result.success(listOf(track("Stale")))
        }

        try {
            RouteDraftStore.set(RouteDraftState(tracks = listOf(track("Existing")), selectedIndex = 0, loadedFileName = "existing.gpx"))
            RouteDraftStore.importDraft("first.gpx", timeoutMs = 1_000L) { blockingLoad(firstEntered) }
            withTimeout(5_000L) { firstEntered.await() }
            val timedOut = withTimeout(5_000L) { RouteDraftStore.state.first { !it.importing } }
            assertEquals("first.gpx" to "匯入逾時，請重試", timedOut.importError)
            assertEquals("existing.gpx", timedOut.loadedFileName)
            assertEquals(1, RouteDraftStore.availableImportPermitsForTest())

            RouteDraftStore.importDraft("second.gpx") { blockingLoad(secondEntered) }
            withTimeout(5_000L) { secondEntered.await() }
            RouteDraftStore.cancelImport()
            assertFalse(RouteDraftStore.get().importing)
            assertEquals(0, RouteDraftStore.availableImportPermitsForTest())

            RouteDraftStore.importDraft("third.gpx") { error("A third worker must never execute") }
            val busy = withTimeout(5_000L) { RouteDraftStore.state.first { !it.importing } }
            assertEquals("third.gpx" to "匯入資源忙碌，請稍後重試", busy.importError)
            assertEquals("existing.gpx", busy.loadedFileName)

            release.countDown()
            withTimeout(5_000L) {
                while (RouteDraftStore.availableImportPermitsForTest() != 2) delay(10L)
            }
            RouteDraftStore.importDraft("fresh.gpx") { "fresh.gpx" to Result.success(listOf(track("Fresh"))) }
            val recovered = withTimeout(5_000L) { RouteDraftStore.state.first { !it.importing } }
            assertEquals("fresh.gpx", recovered.loadedFileName)
            assertNull(recovered.importError)
        } finally {
            release.countDown()
            RouteDraftStore.cancelImport()
            withTimeout(5_000L) {
                while (RouteDraftStore.availableImportPermitsForTest() != 2) delay(10L)
            }
        }
    }
}
