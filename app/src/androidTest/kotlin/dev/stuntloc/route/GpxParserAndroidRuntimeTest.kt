package dev.stuntloc.route

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stuntloc.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GpxParserAndroidRuntimeTest {

    @Test
    fun parsesGpx11Gpx10PrefixedAndNamespacelessDocumentsOnAndroidSax() {
        val gpx11 = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="android-test" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><name>GPX11</name><trkseg>
                <trkpt lat="25.0478" lon="121.5170"><ele>15.5</ele></trkpt>
              </trkseg></trk>
            </gpx>
        """.trimIndent().toByteArray()
        val parsed11 = GpxParser.parse(gpx11).getOrThrow()
        assertEquals(1, parsed11.size)
        assertEquals("GPX11", parsed11[0].name)
        assertEquals(15.5, parsed11[0].points[0].elevationM!!, 0.0)

        val gpx10 = """
            <gpx version="1.0" creator="android-test" xmlns="http://www.topografix.com/GPX/1/0">
              <trk><name>GPX10</name><trkseg><trkpt lat="1.0" lon="2.0"/></trkseg></trk>
            </gpx>
        """.trimIndent().toByteArray()
        assertEquals("GPX10", GpxParser.parse(gpx10).getOrThrow().single().name)

        val prefixed = """
            <g:gpx version="1.1" xmlns:g="http://www.topografix.com/GPX/1/1">
              <g:trk><g:trkseg><g:trkpt lat="3.0" lon="4.0"/></g:trkseg></g:trk>
            </g:gpx>
        """.trimIndent().toByteArray()
        assertEquals(listOf(LatLng(3.0, 4.0)), GpxParser.parse(prefixed).getOrThrow().single().positions)

        val noNs = "<gpx><trk><trkseg><trkpt lat='5.0' lon='6.0'/></trkseg></trk></gpx>".toByteArray()
        assertEquals(listOf(LatLng(5.0, 6.0)), GpxParser.parse(noNs).getOrThrow().single().positions)
    }

    @Test
    fun filtersExtensionsSplitsSegmentsMixesTracksAndRoutesAndSanitizesElevation() {
        val xml = """
            <gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1">
              <extensions><trk><trkseg><trkpt lat="9.0" lon="9.0"/></trkseg></trk></extensions>
              <trk>
                <name>Multi</name>
                <trkseg>
                  <extensions><trkpt lat="8.0" lon="8.0"/></extensions>
                  <trkpt lat="25.0" lon="121.0"><ele>NaN</ele></trkpt>
                </trkseg>
                <trkseg>
                  <trkpt lat="25.1" lon="121.1"><ele>Infinity</ele></trkpt>
                </trkseg>
              </trk>
              <rte>
                <name>Planned</name>
                <rtept lat="25.2" lon="121.2"><ele>-Infinity</ele></rtept>
              </rte>
            </gpx>
        """.trimIndent().toByteArray()

        val items = GpxParser.parse(xml).getOrThrow()
        assertEquals(3, items.size)
        assertEquals("Multi (1/2)", items[0].name)
        assertEquals(GpxTrack.Kind.Track, items[0].kind)
        assertEquals(listOf(LatLng(25.0, 121.0)), items[0].positions)
        assertNull(items[0].points.single().elevationM)

        assertEquals("Multi (2/2)", items[1].name)
        assertEquals(GpxTrack.Kind.Track, items[1].kind)
        assertNull(items[1].points.single().elevationM)

        assertEquals("Planned", items[2].name)
        assertEquals(GpxTrack.Kind.Route, items[2].kind)
        assertNull(items[2].points.single().elevationM)
    }

    @Test
    fun rejectsDoctypeAcrossEncodingsAndExcessiveNestingDepth() {
        val decl = "<?xml version=\"1.0\"?><!DoCtYpE gpx><gpx><trk><trkseg><trkpt lat=\"1\" lon=\"2\"/></trkseg></trk></gpx>"
        for (charset in listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_32LE)) {
            val result = GpxParser.parse(decl.toByteArray(charset))
            assertTrue("Expected failure for $charset", result.isFailure)
            assertTrue(
                "Expected DOCTYPE failure message for $charset",
                result.exceptionOrNull()?.message?.contains("DOCTYPE") == true,
            )
        }

        val deepXml = ("<gpx>" + "<extensions>".repeat(GpxParser.MAX_DEPTH) +
            "<trk><trkseg><trkpt lat='1' lon='2'/></trkseg></trk>" +
            "</extensions>".repeat(GpxParser.MAX_DEPTH) + "</gpx>").toByteArray()
        val depthResult = GpxParser.parse(deepXml)
        assertTrue(depthResult.isFailure)
        assertTrue(depthResult.exceptionOrNull()?.message?.contains("nesting limit") == true)
    }

    @Test
    fun parses100kSyntheticGpxOnRealAndroidSaxRuntime() {
        val count = 100_000
        val xml = buildString(count * 44 + 128) {
            append("<gpx version=\"1.1\" xmlns=\"http://www.topografix.com/GPX/1/1\"><trk><name>Bench</name><trkseg>")
            for (i in 0 until count) {
                val lat = 25.0 + i * 0.00001
                append("<trkpt lat=\"").append(lat).append("\" lon=\"121.5\"><ele>12.3</ele></trkpt>")
            }
            append("</trkseg></trk></gpx>")
        }
        val bytes = xml.toByteArray()
        assertTrue(bytes.size <= GpxParser.MAX_BYTES)

        val startMs = SystemClock.elapsedRealtime()
        val tracks = GpxParser.parse(bytes).getOrThrow()
        val elapsedMs = SystemClock.elapsedRealtime() - startMs

        Log.i("GpxParserAndroidRuntimeTest", "Parsed $count points (${bytes.size} bytes) in ${elapsedMs}ms")
        assertEquals(1, tracks.size)
        assertEquals(count, tracks[0].points.size)
        assertEquals(12.3, tracks[0].points.first().elevationM!!, 0.0)
    }
}
