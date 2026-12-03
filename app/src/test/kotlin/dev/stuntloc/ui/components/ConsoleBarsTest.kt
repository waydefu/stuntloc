package dev.stuntloc.ui.components

import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ConsoleBarsTest {

    private val running = MockState.Running(
        current = LatLng(25.0339, 121.5645),
        source = MockSource.Fixed,
        accuracyM = 5f,
        verified = true,
        pushCount = 1L,
        startedAtElapsedMs = 1_000L,
    )

    @Test
    fun `isStoppable is true only for Starting and Running`() {
        assertFalse(MockState.Idle.isStoppable())
        assertTrue(MockState.Starting.isStoppable())
        assertFalse(MockState.NeedLocationPermission.isStoppable())
        assertFalse(MockState.NeedLocationEnabled.isStoppable())
        assertFalse(MockState.NeedDevOptionsSelection.isStoppable())
        assertTrue(running.isStoppable())
        assertFalse(MockState.Stopping.isStoppable())
        assertFalse(MockState.Failed("err").isStoppable())
    }

    @Test
    fun `shouldSuppressAutoAbout is false only for Idle`() {
        assertFalse(shouldSuppressAutoAbout(MockState.Idle))
        assertTrue(shouldSuppressAutoAbout(MockState.Starting))
        assertTrue(shouldSuppressAutoAbout(MockState.NeedLocationPermission))
        assertTrue(shouldSuppressAutoAbout(MockState.NeedLocationEnabled))
        assertTrue(shouldSuppressAutoAbout(MockState.NeedDevOptionsSelection))
        assertTrue(shouldSuppressAutoAbout(running))
        assertTrue(shouldSuppressAutoAbout(MockState.Stopping))
        assertTrue(shouldSuppressAutoAbout(MockState.Failed("err")))
    }
}
