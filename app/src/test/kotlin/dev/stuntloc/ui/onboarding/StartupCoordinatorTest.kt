package dev.stuntloc.ui.onboarding

import dev.stuntloc.copy.SevenPoolBagCodec
import dev.stuntloc.copy.SevenPoolDrawer
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.data.SettingsIssue
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StartupCoordinatorTest {

    private val running = MockState.Running(
        current = LatLng(25.0339, 121.5645),
        source = MockSource.Fixed,
        accuracyM = 5f,
        verified = true,
        pushCount = 3L,
        startedAtElapsedMs = 1_000L,
    )

    @Test
    fun `OB01 startup phase handles loading fresh legacy version bump and read IO error`() {
        assertEquals(StartupPhase.Loading, resolveStartupPhase(null))

        val fresh = SettingsDefaults.fallback()
        assertEquals(
            StartupPhase.NoticeRequired(isVersionUpgrade = false, isLegacyMigration = false),
            resolveStartupPhase(fresh),
        )

        val legacy = fresh.copy(legacyWarningRead = true, acknowledgedNoticeVersion = 0)
        assertEquals(
            StartupPhase.NoticeRequired(isVersionUpgrade = false, isLegacyMigration = true),
            resolveStartupPhase(legacy),
        )

        val current = fresh.copy(acknowledgedNoticeVersion = 1, warningRead = true)
        assertEquals(StartupPhase.ConsoleReady, resolveStartupPhase(current, currentNoticeVersion = 1))

        val upgraded = current.copy(acknowledgedNoticeVersion = 1)
        assertEquals(
            StartupPhase.NoticeRequired(isVersionUpgrade = true, isLegacyMigration = false),
            resolveStartupPhase(upgraded, currentNoticeVersion = 2),
        )

        val readIoError = fresh.copy(acknowledgedNoticeVersion = 1, loadIssue = SettingsIssue.ReadIoError)
        assertEquals(
            StartupPhase.NoticeRequired(isVersionUpgrade = false, isLegacyMigration = false),
            resolveStartupPhase(readIoError, currentNoticeVersion = 1),
        )
    }

    @Test
    fun `OB02 U17-04 cold start draws once and ignores rotation recomposition or background return`() {
        val controller = AboutSessionController(SevenPoolDrawer(random = Random(123)))

        val firstAction = controller.onConsoleReady(MockState.Idle, persistedBagRaw = null)
        assertNotNull(firstAction)
        assertTrue(controller.coldStartTriggered)
        assertTrue(controller.isVisible)
        assertEquals(7, firstAction!!.draw.lines.size)

        // Rotation / recomposition / return from background must not re-fire or redraw.
        assertNull(controller.onConsoleReady(MockState.Idle, firstAction.serializedBag))
        assertEquals(firstAction.draw, controller.activeDraw)

        controller.dismiss()
        assertFalse(controller.isVisible)
        assertNull(controller.onConsoleReady(MockState.Idle, firstAction.serializedBag))
        assertFalse(controller.isVisible)
    }

    @Test
    fun `U17-05 auto ABOUT is suppressed during unsafe states and never ambushes after stopping`() {
        val unsafeStates = listOf(
            MockState.Starting,
            MockState.Stopping,
            running,
            MockState.NeedLocationPermission,
            MockState.NeedLocationEnabled,
            MockState.NeedDevOptionsSelection,
            MockState.Failed("cleanup error"),
        )
        for (unsafe in unsafeStates) {
            val controller = AboutSessionController(SevenPoolDrawer(random = Random(9)))
            assertNull(controller.onConsoleReady(unsafe, null), "must suppress for $unsafe")
            assertTrue(controller.coldStartTriggered)
            assertFalse(controller.isVisible)
            // Even after transitioning back to Idle mid-session, ABOUT must NOT ambush the user.
            assertNull(controller.onConsoleReady(MockState.Idle, null))
            assertFalse(controller.isVisible)
        }
    }

    @Test
    fun `manual open draws fresh combination even after cold start and degrades cleanly on persist failure`() {
        val controller = AboutSessionController(SevenPoolDrawer(random = Random(55)))
        val initial = controller.onConsoleReady(MockState.Idle, persistedBagRaw = null)!!
        controller.dismiss()

        // Persistence fails; in-memory bag must still be preserved and UI remains unblocked.
        controller.onPersistResult(initial.serializedBag, Result.failure(IOException("disk full")))
        assertTrue(controller.lastPersistFailed)

        // Manual open uses in-memory bag (not stale persistedBagRaw) and draws a different 7-line combo.
        val manualSerialized = controller.openManual(persistedBagRaw = null)
        val secondDraw = controller.activeDraw!!
        assertTrue(controller.isVisible)
        assertNotEquals(initial.draw.lines.map { it.id }, secondDraw.lines.map { it.id })
        assertEquals(secondDraw.nextState, SevenPoolBagCodec.decode(manualSerialized))

        controller.onPersistResult(manualSerialized, Result.success(Unit))
        assertFalse(controller.lastPersistFailed)
    }

    @Test
    fun `bindOwner and resetSessionIfOwner ignore stale owner and preserve bag across warm restart`() {
        val controller = AboutSessionController(SevenPoolDrawer(random = Random(88)))
        controller.bindOwner(1L)
        val draw1 = controller.onConsoleReady(MockState.Idle, persistedBagRaw = null)!!
        controller.onPersistResult(draw1.serializedBag, Result.failure(IOException("disk full")))
        assertTrue(controller.lastPersistFailed)

        // Newer Activity binds before older Activity's onDestroy runs.
        controller.bindOwner(2L)
        assertFalse(controller.resetSessionIfOwner(1L))
        assertTrue(controller.coldStartTriggered)
        assertTrue(controller.isVisible)
        assertTrue(controller.lastPersistFailed)

        // Matching owner finishes -> resets session flags & persist error, keeps in-memory bagState for warm restart.
        assertTrue(controller.resetSessionIfOwner(2L))
        assertFalse(controller.coldStartTriggered)
        assertFalse(controller.isVisible)
        assertFalse(controller.lastPersistFailed)
        assertNull(controller.activeDraw)
        assertEquals(draw1.draw.nextState, controller.bagState)

        // Warm restart uses preserved in-memory bagState rather than stale persistedBagRaw = null.
        controller.bindOwner(3L)
        val draw2 = controller.onConsoleReady(MockState.Idle, persistedBagRaw = null)!!
        assertNotEquals(draw1.draw.lines.map { it.id }, draw2.draw.lines.map { it.id })
    }

    @Test
    fun `stale persist results cannot replace the current draw status or revive a closed session`() {
        val controller = AboutSessionController(SevenPoolDrawer(random = Random(42)))
        val first = controller.onConsoleReady(MockState.Idle, null)!!
        val second = controller.openManual(null)
        controller.onPersistResult(second, Result.failure(IOException("write failed")))
        assertTrue(controller.lastPersistFailed)
        controller.onPersistResult(first.serializedBag, Result.success(Unit))
        assertTrue(controller.lastPersistFailed)
        controller.resetSession()
        controller.onPersistResult(second, Result.failure(IOException("late failure")))
        assertFalse(controller.lastPersistFailed)
    }

    @Test
    fun `bag writer serializes writes and coalesces pending snapshots to the newest`() = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job(coroutineContext[Job]))
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        val writes = mutableListOf<String>()
        val writer = AboutBagWriter(scope) { bag, result ->
            assertTrue(result.isSuccess)
            if (bag == "third") finished.complete(Unit)
        }
        val write: suspend (String) -> Result<Unit> = { bag ->
            writes.add(bag)
            if (bag == "first") {
                entered.complete(Unit)
                release.await()
            }
            Result.success(Unit)
        }
        try {
            writer.submit("first", write)
            withTimeout(2_000) { entered.await() }
            writer.submit("second", write)
            writer.submit("third", write)
            release.complete(Unit)
            withTimeout(2_000) { finished.await() }
            assertEquals(listOf("first", "third"), writes)
        } finally {
            scope.cancel()
        }
    }
}
