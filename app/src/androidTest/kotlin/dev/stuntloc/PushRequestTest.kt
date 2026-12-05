package dev.stuntloc

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PushRequestTest {
    @Test
    fun restoresSinglePointIncludingSpeedAndLoop() {
        val request = PushRequest(listOf(LatLng(10.0, 20.0)), MockSource.Route, speedMps = 3.5, loop = true)
        val state = Bundle().also(request::saveTo)

        assertEquals(request, PushRequest.restoreFrom(state))
    }

    @Test
    fun restoresEarlierSavedStateWithTheOriginalDefaults() {
        val state = Bundle().apply {
            putString("pending_source", MockSource.Fixed.name)
            putDouble("pending_lat", 10.0)
            putDouble("pending_lon", 20.0)
        }

        assertEquals(PushRequest(listOf(LatLng(10.0, 20.0)), MockSource.Fixed), PushRequest.restoreFrom(state))
    }

    @Test
    fun doesNotPersistMultiPointRoutesInTheActivityBundle() {
        val request = PushRequest(listOf(LatLng(10.0, 20.0), LatLng(11.0, 21.0)), MockSource.Route, loop = true)

        assertNull(PushRequest.restoreFrom(Bundle().also(request::saveTo)))
    }
}
