package dev.stuntloc.route

import dev.stuntloc.geo.LatLng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GpxParserTest {

    private fun parse(xml: String) = GpxParser.parse(xml.toByteArray())

    private val twoPointTrack = """
        <?xml version="1.0" encoding="UTF-8"?>
        <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
          <trk>
            <name>Morning walk</name>
            <trkseg>
              <trkpt lat="25.0478" lon="121.5170"><ele>12.5</ele></trkpt>
              <trkpt lat="25.0339" lon="121.5645"></trkpt>
            </trkseg>
          </trk>
        </gpx>
    """.trimIndent()

    @Test
    fun `reads a standard track`() {
        val tracks = parse(twoPointTrack).getOrThrow()
        assertEquals(1, tracks.size)
        assertEquals("Morning walk", tracks[0].name)
        assertEquals(2, tracks[0].points.size)
        assertEquals(LatLng(25.0478, 121.5170), tracks[0].points[0].position)
        assertEquals(12.5, tracks[0].points[0].elevationM)
        assertNull(tracks[0].points[1].elevationM)
    }

    @Test
    fun `reads a file that uses a namespace prefix`() {
        val tracks = parse(
            """
            <?xml version="1.0"?>
            <gpx:gpx version="1.1" creator="t" xmlns:gpx="http://www.topografix.com/GPX/1/1">
              <gpx:trk><gpx:trkseg>
                <gpx:trkpt lat="1.0" lon="2.0"/>
                <gpx:trkpt lat="1.5" lon="2.5"/>
              </gpx:trkseg></gpx:trk>
            </gpx:gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals(2, tracks[0].points.size)
    }

    @Test
    fun `reads several tracks`() {
        val tracks = parse(
            """
            <gpx version="1.1" creator="t" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><name>A</name><trkseg><trkpt lat="1" lon="2"/></trkseg></trk>
              <trk><name>B</name><trkseg><trkpt lat="3" lon="4"/></trkseg></trk>
            </gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals(listOf("A", "B"), tracks.map { it.name })
    }

    @Test
    fun `falls back to route points when there is no track`() {
        val tracks = parse(
            """
            <gpx version="1.1" creator="t" xmlns="http://www.topografix.com/GPX/1/1">
              <rte><name>Planned</name>
                <rtept lat="25.0" lon="121.0"/>
                <rtept lat="25.1" lon="121.1"/>
              </rte>
            </gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals("Planned", tracks[0].name)
        assertEquals(2, tracks[0].points.size)
    }

    @Test
    fun `skips a point with no coordinates instead of failing the file`() {
        val tracks = parse(
            """
            <gpx version="1.1" creator="t" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><trkseg>
                <trkpt lat="1.0" lon="2.0"/>
                <trkpt lon="3.0"/>
                <trkpt lat="4.0"/>
                <trkpt lat="not-a-number" lon="5.0"/>
                <trkpt lat="6.0" lon="7.0"/>
              </trkseg></trk>
            </gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals(2, tracks[0].points.size)
    }

    @Test
    fun `skips a point outside the valid coordinate range`() {
        val tracks = parse(
            """
            <gpx version="1.1" creator="t" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><trkseg>
                <trkpt lat="91.0" lon="0.0"/>
                <trkpt lat="0.0" lon="181.0"/>
                <trkpt lat="1.0" lon="2.0"/>
              </trkseg></trk>
            </gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals(1, tracks[0].points.size)
    }

    @Test
    fun `a track with no usable points is not returned`() {
        val result = parse(
            """
            <gpx version="1.1" creator="t" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><trkseg><trkpt lat="bad" lon="bad"/></trkseg></trk>
            </gpx>
            """.trimIndent(),
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `finds a DOCTYPE in UTF-8 and in UTF-16 of either byte order, any case`() {
        val decl = "<?xml version=\"1.0\"?><!doctype gpx><gpx/>"
        assertTrue(GpxParser.containsDoctype(decl.toByteArray(Charsets.UTF_8)))
        assertTrue(GpxParser.containsDoctype(decl.toByteArray(Charsets.UTF_16LE)))
        assertTrue(GpxParser.containsDoctype(decl.toByteArray(Charsets.UTF_16BE)))
        assertTrue(GpxParser.parse(decl.toByteArray(Charsets.UTF_16)).isFailure)
        assertFalse(GpxParser.containsDoctype("<gpx><trk/></gpx>".toByteArray()))
    }

    @Test
    fun `stream input reads to the end and still caps size`() {
        val gpx = "<gpx><trk><trkseg><trkpt lat=\"1\" lon=\"2\"/></trkseg></trk></gpx>"
        assertEquals(1, GpxParser.parse(gpx.byteInputStream()).getOrThrow().size)
        assertTrue(GpxParser.parse(ByteArray(GpxParser.MAX_BYTES + 1) { ' '.code.toByte() }.inputStream()).isFailure)
    }

    @Test
    fun `rejects a DOCTYPE declaration`() {
        // XXE guard. A GPX file is untrusted input; this one would read
        // /etc/passwd into the track name if DOCTYPE were allowed.
        val result = parse(
            """
            <?xml version="1.0"?>
            <!DOCTYPE gpx [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <gpx version="1.1" creator="t" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><name>&xxe;</name><trkseg><trkpt lat="1" lon="2"/></trkseg></trk>
            </gpx>
            """.trimIndent(),
        )
        assertTrue(result.isFailure, "DOCTYPE must be rejected")
    }

    @Test
    fun `rejects an empty file`() {
        assertTrue(GpxParser.parse(ByteArray(0)).isFailure)
        assertTrue(parse("   ").isFailure)
    }

    @Test
    fun `rejects XML that is not GPX`() {
        assertTrue(parse("<html><body>nope</body></html>").isFailure)
    }

    @Test
    fun `rejects malformed XML`() {
        assertTrue(parse("<gpx><trk>unclosed").isFailure)
    }

    @Test
    fun `rejects a file over the size cap`() {
        val oversize = ByteArray(GpxParser.MAX_BYTES + 1) { '.'.code.toByte() }
        assertTrue(GpxParser.parse(oversize).isFailure)
    }

    @Test
    fun `reads from a stream`() {
        val tracks = GpxParser.parse(twoPointTrack.byteInputStream()).getOrThrow()
        assertEquals(2, tracks[0].points.size)
    }

    @Test
    fun `positions feed straight into a route walker`() {
        val track = parse(twoPointTrack).getOrThrow().first()
        assertEquals(2, track.positions.size)
        assertEquals(LatLng(25.0339, 121.5645), track.positions.last())
    }
}
