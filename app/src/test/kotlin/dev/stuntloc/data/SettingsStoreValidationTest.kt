package dev.stuntloc.data

import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.theme.GlowLevel
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsStoreValidationTest {

    @Test
    fun `empty preferences yield defaults without loadIssue`() {
        val settings = preferencesOf().toValidatedSettings()
        assertEquals(SettingsDefaults.fallback(null), settings)
        assertFalse(settings.warningRead)
        assertEquals(0, settings.acknowledgedNoticeVersion)
        assertFalse(settings.legacyWarningRead)
        assertNull(settings.aboutCopyBagRaw)
        assertNull(settings.loadIssue)
    }

    @Test
    fun `leftover panel_mode from the light-panel era is ignored without loadIssue`() {
        val settings = preferencesOf(stringPreferencesKey("panel_mode") to "Light").toValidatedSettings()
        assertEquals(GlowLevel.Standard, settings.glowLevel)
        assertNull(settings.loadIssue)
    }

    @Test
    fun `valid stored preferences with current notice version are preserved without loadIssue`() {
        val prefs = preferencesOf(
            SettingsKeys.TARGET_LAT to 24.1477,
            SettingsKeys.TARGET_LON to 120.6736,
            SettingsKeys.RADIUS to 1_000_000.0,
            SettingsKeys.WARNING_READ to true,
            SettingsKeys.ACKNOWLEDGED_NOTICE_VERSION to SettingsDefaults.CURRENT_NOTICE_VERSION,
            SettingsKeys.ABOUT_COPY_BAG_V1 to "v1|L:rem=E001;last=;drawn=#sel=",
            SettingsKeys.MAP_STYLE to "https://example.com/custom.json",
            SettingsKeys.SPEED to 1_000.0,
            SettingsKeys.LOOP to true,
            SettingsKeys.GLOW_LEVEL to GlowLevel.Low.name,
        )
        val settings = prefs.toValidatedSettings()
        assertEquals(LatLng(24.1477, 120.6736), settings.target)
        assertEquals(1_000_000.0, settings.radiusM)
        assertTrue(settings.warningRead)
        assertEquals(SettingsDefaults.CURRENT_NOTICE_VERSION, settings.acknowledgedNoticeVersion)
        assertFalse(settings.legacyWarningRead)
        assertEquals("v1|L:rem=E001;last=;drawn=#sel=", settings.aboutCopyBagRaw)
        assertEquals("https://example.com/custom.json", settings.mapStyleUrl)
        assertEquals(1_000.0, settings.speedKmh)
        assertTrue(settings.loopRoute)
        assertEquals(GlowLevel.Low, settings.glowLevel)
        assertNull(settings.loadIssue)
    }

    @Test
    fun `legacy warning_read true without version requires V3 notice re-confirmation`() {
        val legacyPrefs = preferencesOf(
            SettingsKeys.WARNING_READ to true,
            SettingsKeys.RADIUS to 120.0,
        )
        val settings = legacyPrefs.toValidatedSettings()
        assertEquals(120.0, settings.radiusM)
        assertEquals(0, settings.acknowledgedNoticeVersion)
        assertTrue(settings.legacyWarningRead)
        assertFalse(settings.warningRead)
        assertNull(settings.loadIssue)
    }

    @Test
    fun `negative acknowledged notice version recovers to 0 and flags RecoveredInvalidFields`() {
        val prefs = preferencesOf(
            SettingsKeys.WARNING_READ to true,
            SettingsKeys.ACKNOWLEDGED_NOTICE_VERSION to -3,
        )
        val settings = prefs.toValidatedSettings()
        assertEquals(0, settings.acknowledgedNoticeVersion)
        assertFalse(settings.legacyWarningRead)
        assertFalse(settings.warningRead)
        assertEquals(SettingsIssue.RecoveredInvalidFields, settings.loadIssue)
    }

    @Test
    fun `invalid radius speed style url target and glowLevel recover to defaults and flag issue`() {
        val badLat = preferencesOf(SettingsKeys.TARGET_LAT to 95.0, SettingsKeys.TARGET_LON to 121.0)
            .toValidatedSettings()
        assertEquals(SettingsDefaults.TARGET, badLat.target)
        assertEquals(SettingsIssue.RecoveredInvalidFields, badLat.loadIssue)

        val halfCoord = preferencesOf(SettingsKeys.TARGET_LAT to 25.0).toValidatedSettings()
        assertEquals(SettingsDefaults.TARGET, halfCoord.target)
        assertEquals(SettingsIssue.RecoveredInvalidFields, halfCoord.loadIssue)

        for (badRadius in listOf(1.0, 0.0, -5.0, 1_000_000.1, Double.NaN, Double.POSITIVE_INFINITY)) {
            val s = preferencesOf(SettingsKeys.RADIUS to badRadius).toValidatedSettings()
            assertEquals(SettingsDefaults.RADIUS_M, s.radiusM, "radius=$badRadius")
            assertEquals(SettingsIssue.RecoveredInvalidFields, s.loadIssue, "radius=$badRadius")
        }

        for (badSpeed in listOf(0.0, -1.0, 1_000.1, Double.NaN, Double.NEGATIVE_INFINITY)) {
            val s = preferencesOf(SettingsKeys.SPEED to badSpeed).toValidatedSettings()
            assertEquals(SettingsDefaults.SPEED_KMH, s.speedKmh, "speed=$badSpeed")
            assertEquals(SettingsIssue.RecoveredInvalidFields, s.loadIssue, "speed=$badSpeed")
        }

        for (badUrl in listOf("http://example.com/style.json", "not-a-url", "")) {
            val s = preferencesOf(SettingsKeys.MAP_STYLE to badUrl).toValidatedSettings()
            assertEquals(SettingsDefaults.MAP_STYLE_URL, s.mapStyleUrl, "url=$badUrl")
            assertEquals(SettingsIssue.RecoveredInvalidFields, s.loadIssue, "url=$badUrl")
        }

        val badPanel = preferencesOf(SettingsKeys.GLOW_LEVEL to "UnknownMode").toValidatedSettings()
        assertEquals(GlowLevel.Standard, badPanel.glowLevel)
        assertEquals(SettingsIssue.RecoveredInvalidFields, badPanel.loadIssue)
    }

    @Test
    fun `acceptNotice and saveAboutCopyBag persist values and surface IOException failures`() = runBlocking {
        val stored = AtomicReference(preferencesOf())
        val store = SettingsStore(
            data = flowOf(stored.get()),
            writePrefs = { block ->
                val mutable = stored.get().toMutablePreferences()
                block(mutable)
                stored.set(mutable.toPreferences())
            },
        )

        assertTrue(store.acceptNotice(2).isSuccess)
        assertEquals(2, stored.get()[SettingsKeys.ACKNOWLEDGED_NOTICE_VERSION])
        assertEquals(true, stored.get()[SettingsKeys.WARNING_READ])
        assertTrue(stored.get().toValidatedSettings().warningRead)
        assertFalse(stored.get().toValidatedSettings().legacyWarningRead)

        assertTrue(store.saveAboutCopyBag("v1|bag-data#sel=").isSuccess)
        assertEquals("v1|bag-data#sel=", stored.get()[SettingsKeys.ABOUT_COPY_BAG_V1])
        assertEquals("v1|bag-data#sel=", stored.get().toValidatedSettings().aboutCopyBagRaw)

        assertTrue(store.acceptNotice(-1).isFailure)

        val ioFailStore = SettingsStore(
            data = flowOf(preferencesOf()),
            writePrefs = { throw IOException("disk full") },
        )
        assertTrue(ioFailStore.acceptNotice().isFailure)
        assertTrue(ioFailStore.saveAboutCopyBag("v1|x#sel=").isFailure)
    }

    @Test
    fun `settings flow recovers from IOException and rethrows non-IO errors`() = runBlocking {
        val ioStore = SettingsStore(
            data = flow { throw IOException("disk read failed") },
            writePrefs = {},
        )
        assertEquals(
            SettingsDefaults.fallback(SettingsIssue.ReadIoError),
            ioStore.settings.first(),
        )

        val bugStore = SettingsStore(
            data = flow { throw IllegalStateException("unexpected") },
            writePrefs = {},
        )
        var rethrown = false
        try {
            bugStore.settings.first()
        } catch (_: IllegalStateException) {
            rethrown = true
        }
        assertTrue(rethrown)
    }

    @Test
    fun `long-lived collector recovers from IOException after subsequent editSafely write`() = runBlocking {
        val shouldFail = AtomicBoolean(true)
        val stored = AtomicReference(preferencesOf())
        val store = SettingsStore(
            data = flow {
                if (shouldFail.get()) throw IOException("transient read error")
                emit(stored.get())
            },
            writePrefs = { block ->
                val mutable = stored.get().toMutablePreferences()
                block(mutable)
                stored.set(mutable.toPreferences())
                shouldFail.set(false)
            },
        )
        val collected = mutableListOf<Settings>()
        val firstReceived = CompletableDeferred<Unit>()
        val recoveredReceived = CompletableDeferred<Unit>()
        val collector = launch {
            store.settings.collect { value ->
                collected.add(value)
                when (collected.size) {
                    1 -> firstReceived.complete(Unit)
                    2 -> recoveredReceived.complete(Unit)
                }
            }
        }
        try {
            withTimeout(2_000L) { firstReceived.await() }
            assertEquals(SettingsDefaults.fallback(SettingsIssue.ReadIoError), collected[0])

            assertTrue(store.setRadius(250.0).isSuccess)
            withTimeout(2_000L) { recoveredReceived.await() }
            assertEquals(250.0, collected[1].radiusM)
            assertNull(collected[1].loadIssue)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun `write methods validate input catch IOException and rethrow CancellationException`() = runBlocking {
        val writes = AtomicInteger(0)
        val okStore = SettingsStore(
            data = flowOf(preferencesOf()),
            writePrefs = { writes.incrementAndGet() },
        )

        assertTrue(okStore.setRadius(50.0).isSuccess)
        assertTrue(okStore.setSpeedKmh(12.0).isSuccess)
        assertTrue(okStore.setMapStyleUrl(" https://example.com/style.json ").isSuccess)
        assertTrue(okStore.setTarget(LatLng(25.0339, 121.5645)).isSuccess)
        assertTrue(okStore.setWarningRead(true).isSuccess)
        assertTrue(okStore.setLoopRoute(true).isSuccess)
        assertTrue(okStore.setGlowLevel(GlowLevel.Low).isSuccess)
        assertEquals(7, writes.get())

        // Invalid inputs fail without invoking writePrefs.
        val beforeInvalid = writes.get()
        assertTrue(okStore.setRadius(1.0).isFailure)
        assertTrue(okStore.setRadius(1_000_001.0).isFailure)
        assertTrue(okStore.setRadius(Double.NaN).isFailure)
        assertTrue(okStore.setSpeedKmh(0.0).isFailure)
        assertTrue(okStore.setSpeedKmh(1_001.0).isFailure)
        assertTrue(okStore.setSpeedKmh(Double.POSITIVE_INFINITY).isFailure)
        assertTrue(okStore.setMapStyleUrl("http://example.com/style.json").isFailure)
        assertTrue(okStore.setMapStyleUrl("bad url").isFailure)
        assertEquals(beforeInvalid, writes.get())

        val ioFailStore = SettingsStore(
            data = flowOf(preferencesOf()),
            writePrefs = { throw IOException("disk full") },
        )
        val ioRes = ioFailStore.setRadius(100.0)
        assertTrue(ioRes.isFailure)
        assertTrue(ioRes.exceptionOrNull() is IOException)

        val cancelStore = SettingsStore(
            data = flowOf(preferencesOf()),
            writePrefs = { throw CancellationException("cancelled") },
        )
        var cancelled = false
        try {
            cancelStore.setRadius(100.0)
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
    }

    @Test
    fun `retry notification is never lost before retryWhen waits and wakes multiple collectors`() = runBlocking {
        val shouldFail = AtomicBoolean(true)
        val stored = AtomicReference(preferencesOf())
        lateinit var store: SettingsStore
        val triggeredDuringEmit = AtomicBoolean(false)
        store = SettingsStore(
            data = flow {
                if (shouldFail.get()) throw IOException("transient read error")
                emit(stored.get())
            },
            writePrefs = { block ->
                val mutable = stored.get().toMutablePreferences()
                block(mutable)
                stored.set(mutable.toPreferences())
            },
        )

        val firstRecovered = CompletableDeferred<Double>()
        val secondRecovered = CompletableDeferred<Double>()

        val collector1 = launch {
            store.settings.collect { s ->
                if (s.loadIssue == SettingsIssue.ReadIoError && triggeredDuringEmit.compareAndSet(false, true)) {
                    // Called synchronously while retryWhen is emitting fallback (before retryEpoch.first waits).
                    shouldFail.set(false)
                    store.retryRead()
                } else if (s.loadIssue == null) {
                    firstRecovered.complete(s.radiusM)
                }
            }
        }
        val collector2 = launch {
            store.settings.collect { s ->
                if (s.loadIssue == null) {
                    secondRecovered.complete(s.radiusM)
                }
            }
        }
        try {
            assertEquals(SettingsDefaults.RADIUS_M, withTimeout(2_000L) { firstRecovered.await() })
            assertEquals(SettingsDefaults.RADIUS_M, withTimeout(2_000L) { secondRecovered.await() })
        } finally {
            collector1.cancel()
            collector2.cancel()
        }
    }

    @Test
    fun `editSafely notification is never lost when triggered synchronously during IOError fallback emit`() = runBlocking {
        val shouldFail = AtomicBoolean(true)
        val stored = AtomicReference(preferencesOf())
        lateinit var store: SettingsStore
        store = SettingsStore(
            data = flow {
                if (shouldFail.get()) throw IOException("transient read error")
                emit(stored.get())
            },
            writePrefs = { block ->
                val mutable = stored.get().toMutablePreferences()
                block(mutable)
                stored.set(mutable.toPreferences())
                shouldFail.set(false)
            },
        )
        val wroteDuringEmit = AtomicBoolean(false)
        val recovered = CompletableDeferred<Double>()
        val collector = launch {
            store.settings.collect { s ->
                if (s.loadIssue == SettingsIssue.ReadIoError && wroteDuringEmit.compareAndSet(false, true)) {
                    // Launch write before retryEpoch.first starts awaiting if fast, or trigger write directly.
                    assertTrue(store.setRadius(320.0).isSuccess)
                } else if (s.loadIssue == null) {
                    recovered.complete(s.radiusM)
                }
            }
        }
        try {
            assertEquals(320.0, withTimeout(2_000L) { recovered.await() })
        } finally {
            collector.cancel()
        }
    }
}
