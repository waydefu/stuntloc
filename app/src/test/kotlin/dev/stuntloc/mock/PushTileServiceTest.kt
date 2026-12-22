package dev.stuntloc.mock

import dev.stuntloc.R
import dev.stuntloc.geo.LatLng
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.w3c.dom.Element

class PushTileServiceTest {
    private val running = MockState.Running(
        current = LatLng(25.0339, 121.5645),
        source = MockSource.Route,
        accuracyM = 5f,
        verified = true,
        pushCount = 1L,
        startedAtElapsedMs = 1_000L,
    )

    @Test
    fun `lit and stopping on tap only while there is something to stop`() {
        assertEquals(TileLook(true, R.string.tile_running), tileLook(running))
        assertEquals(TileLook(true, R.string.flag_starting), tileLook(MockState.Starting))
        assertEquals(TileLook(false, R.string.flag_stopping), tileLook(MockState.Stopping))
        assertEquals(TileLook(false, R.string.flag_off), tileLook(MockState.Idle))
    }

    @Test
    fun `an unverified run says so`() {
        assertEquals(TileLook(true, R.string.flag_unverified), tileLook(running.copy(verified = false)))
    }

    @Test
    fun `what needs the app names the reason and opens it`() {
        assertEquals(TileLook(false, R.string.strip_need_permission), tileLook(MockState.NeedLocationPermission))
        assertEquals(TileLook(false, R.string.strip_need_location), tileLook(MockState.NeedLocationEnabled))
        assertEquals(TileLook(false, R.string.strip_need_dev_options), tileLook(MockState.NeedDevOptionsSelection))
        assertEquals(TileLook(false, R.string.hud_failed), tileLook(MockState.Failed("x")))
        // Stopping the service would not retry the cleanup; the app's key does.
        assertEquals(TileLook(false, R.string.status_cleanup_unconfirmed), tileLook(MockState.Failed("x", needsCleanup = true)))
    }

    @Test
    fun `a push every second leaves the look unchanged`() {
        val next = running.copy(current = LatLng(25.034, 121.565), pushCount = 2L, lastPushElapsedMs = 2_000L, routeFraction = 0.5f)
        assertEquals(tileLook(running), tileLook(next))
    }

    @Test
    fun `only the system can bind the tile, and it asks for the state each time the panel opens`() {
        val services = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/AndroidManifest.xml")).getElementsByTagName("service")
        val tile = (0 until services.length).map { services.item(it) as Element }
            .single { it.getAttribute("android:name") == ".mock.PushTileService" }
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", tile.getAttribute("android:permission"))
        // An active tile would keep showing a run whose process was killed.
        assertEquals(0, tile.getElementsByTagName("meta-data").length)
    }
}
