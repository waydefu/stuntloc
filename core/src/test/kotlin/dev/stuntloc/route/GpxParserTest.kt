package dev.stuntloc.route

import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.RouteWalker
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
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
    fun `finds a DOCTYPE in UTF-8 UTF-16 and UTF-32 of either byte order, any case`() {
        for (decl in listOf(
            "<?xml version=\"1.0\"?><!doctype gpx><gpx><trk><trkseg><trkpt lat=\"1\" lon=\"2\"/></trkseg></trk></gpx>",
            "<?xml version=\"1.0\"?><!DoCtYpE gpx><gpx><trk><trkseg><trkpt lat=\"1\" lon=\"2\"/></trkseg></trk></gpx>",
        )) {
            for (charset in listOf(
                Charsets.UTF_8,
                Charsets.UTF_16LE,
                Charsets.UTF_16BE,
                Charsets.UTF_32LE,
                Charsets.UTF_32BE,
            )) {
                val bytes = decl.toByteArray(charset)
                assertTrue(GpxParser.containsDoctype(bytes), "containsDoctype should match $charset")
                val result = GpxParser.parse(bytes)
                assertTrue(result.isFailure, "parse should reject DOCTYPE for $charset")
                assertTrue(
                    result.exceptionOrNull()?.message?.contains("DOCTYPE") == true,
                    "failure message should mention DOCTYPE for $charset",
                )
            }
        }
        assertTrue(GpxParser.parse("<?xml version=\"1.0\"?><!doctype gpx><gpx/>".toByteArray(Charsets.UTF_16)).isFailure)
        assertFalse(GpxParser.containsDoctype("<gpx><trk/></gpx>".toByteArray()))
        assertFalse(GpxParser.containsDoctype("<gpx><trk><name><!notdoctype></name></trk></gpx>".toByteArray()))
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

    // Round 5 §4 JVM fixtures & T02/T03/T04 regressions

    @Test
    fun `round5 fixture 1 accepts namespace-less valid gpx`() {
        val tracks = parse("<gpx><trk><trkseg><trkpt lat='1' lon='2'/></trkseg></trk></gpx>").getOrThrow()
        assertEquals(1, tracks.size)
        assertEquals(listOf(LatLng(1.0, 2.0)), tracks[0].positions)
    }

    @Test
    fun `round5 fixture 3 rejects non-gpx root even when trk and trkpt exist`() {
        assertTrue(parse("<html><trk><trkpt lat='1' lon='2'/></trk></html>").isFailure)
        assertTrue(parse("<html><trk><trkseg><trkpt lat='1' lon='2'/></trkseg></trk></html>").isFailure)
    }

    @Test
    fun `round5 fixture 4 rejects unrelated namespace`() {
        assertTrue(parse("<gpx xmlns='urn:unrelated'><trk><trkpt lat='1' lon='2'/></trk></gpx>").isFailure)
        assertTrue(parse("<gpx xmlns='urn:unrelated'><trk><trkseg><trkpt lat='1' lon='2'/></trkseg></trk></gpx>").isFailure)
    }

    @Test
    fun `round5 fixture 5 strips non-finite elevation and GpxPoint rejects it`() {
        val tracks = parse(
            "<gpx><trk><trkseg>" +
                "<trkpt lat='1' lon='2'><ele>NaN</ele></trkpt>" +
                "<trkpt lat='1.1' lon='2.1'><ele>Infinity</ele></trkpt>" +
                "<trkpt lat='1.2' lon='2.2'><ele>-Infinity</ele></trkpt>" +
                "</trkseg></trk></gpx>",
        ).getOrThrow()
        assertEquals(3, tracks[0].points.size)
        assertNull(tracks[0].points[0].elevationM)
        assertNull(tracks[0].points[1].elevationM)
        assertNull(tracks[0].points[2].elevationM)

        assertThrows(IllegalArgumentException::class.java) { GpxPoint(LatLng(1.0, 2.0), Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { GpxPoint(LatLng(1.0, 2.0), Double.POSITIVE_INFINITY) }
        assertThrows(IllegalArgumentException::class.java) { GpxPoint(LatLng(1.0, 2.0), Double.NEGATIVE_INFINITY) }
    }

    @Test
    fun `round5 fixture 6 rejects doctype gpx`() {
        val result = parse("<!DOCTYPE gpx><gpx><trk><trkseg><trkpt lat='1' lon='2'/></trkseg></trk></gpx>")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("DOCTYPE") == true)
    }

    @Test
    fun `accepts GPX 1_0 namespace and ignores foreign child namespaces`() {
        val gpx10 = parse(
            """
            <gpx version="1.0" creator="t" xmlns="http://www.topografix.com/GPX/1/0">
              <trk><name>Legacy</name><trkseg><trkpt lat="1.0" lon="2.0"/></trkseg></trk>
            </gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals("Legacy", gpx10.single().name)

        val foreignChild = parse(
            """
            <gpx version="1.1" creator="t" xmlns="http://www.topografix.com/GPX/1/1" xmlns:ext="urn:other">
              <trk>
                <ext:name>Wrong</ext:name>
                <name>Right</name>
                <trkseg>
                  <trkpt lat="1.0" lon="2.0"><ext:ele>999</ext:ele></trkpt>
                  <ext:trkpt lat="3.0" lon="4.0"/>
                </trkseg>
              </trk>
            </gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals("Right", foreignChild.single().name)
        assertEquals(1, foreignChild.single().points.size)
        assertNull(foreignChild.single().points.single().elevationM)
    }

    @Test
    fun `splits multiple non-empty track segments with index suffix and keeps single segment name`() {
        val multi = parse(
            """
            <gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1">
              <trk>
                <name>Loop</name>
                <trkseg><trkpt lat="1.0" lon="2.0"/></trkseg>
                <trkseg/>
                <trkseg><trkpt lat="3.0" lon="4.0"/></trkseg>
              </trk>
            </gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals(2, multi.size)
        assertEquals("Loop (1/2)", multi[0].name)
        assertEquals(listOf(LatLng(1.0, 2.0)), multi[0].positions)
        assertEquals("Loop (2/2)", multi[1].name)
        assertEquals(listOf(LatLng(3.0, 4.0)), multi[1].positions)

        val singleWithEmpty = parse(
            """
            <gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1">
              <trk>
                <name>Solo</name>
                <trkseg/>
                <trkseg><trkpt lat="1.0" lon="2.0"/></trkseg>
              </trk>
            </gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals(1, singleWithEmpty.size)
        assertEquals("Solo", singleWithEmpty[0].name)

        val unnamedMulti = parse(
            """
            <gpx>
              <trk>
                <trkseg><trkpt lat="1.0" lon="2.0"/></trkseg>
                <trkseg><trkpt lat="3.0" lon="4.0"/></trkseg>
              </trk>
            </gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals(listOf("(1/2)", "(2/2)"), unnamedMulti.map { it.name })
    }

    @Test
    fun `mixed file preserves both tracks and routes with distinct kind`() {
        val items = parse(
            """
            <gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><name>Recorded</name><trkseg><trkpt lat="25.0" lon="121.0"/></trkseg></trk>
              <rte><name>Planned</name><rtept lat="25.1" lon="121.1"/></rte>
            </gpx>
            """.trimIndent(),
        ).getOrThrow()
        assertEquals(2, items.size)
        assertEquals("Recorded", items[0].name)
        assertEquals(GpxTrack.Kind.Track, items[0].kind)
        assertEquals("Planned", items[1].name)
        assertEquals(GpxTrack.Kind.Route, items[1].kind)
    }

    @Test
    fun `parses and walks 100k point GPX within MAX_BYTES`() {
        val count = 100_000
        val xml = buildString(count * 36 + 128) {
            append("<gpx version=\"1.1\" xmlns=\"http://www.topografix.com/GPX/1/1\"><trk><name>Big</name><trkseg>")
            for (i in 0 until count) {
                val lat = 25.0 + i * 0.00001
                append("<trkpt lat=\"").append(lat).append("\" lon=\"121.5\"/>")
            }
            append("</trkseg></trk></gpx>")
        }
        val bytes = xml.toByteArray()
        assertTrue(bytes.size <= GpxParser.MAX_BYTES)
        val tracks = GpxParser.parse(bytes).getOrThrow()
        assertEquals(1, tracks.size)
        assertEquals(count, tracks[0].points.size)
        val walker = RouteWalker(tracks[0].positions)
        assertTrue(walker.totalMetres > 0.0)
        assertEquals(tracks[0].positions.first(), walker.positionAt(0.0))
        assertEquals(tracks[0].positions.last(), walker.positionAt(walker.totalMetres))
    }

    @Test
    fun `ignores GPX-like descendants inside extensions`() {
        val data = "<gpx><extensions><trk><trkseg><trkpt lat='3' lon='4'/></trkseg></trk></extensions>" +
            "<trk><trkseg><extensions><trkpt lat='5' lon='6'/></extensions><trkpt lat='1' lon='2'/></trkseg></trk></gpx>"
        assertEquals(listOf(LatLng(1.0, 2.0)), parse(data).getOrThrow().single().positions)
        assertTrue(parse("<gpx><extensions><rte><rtept lat='1' lon='2'/></rte></extensions></gpx>").isFailure)
    }

    @Test
    fun `rejects excessive nesting before allocating a DOM`() {
        val xml = "<gpx>" + "<extensions>".repeat(GpxParser.MAX_DEPTH) +
            "</extensions>".repeat(GpxParser.MAX_DEPTH) + "</gpx>"
        assertTrue(parse(xml).exceptionOrNull()?.message?.contains("nesting limit") == true)
    }

    @Test
    fun `counts empty segments toward file-wide budget`() {
        val xml = "<gpx><trk>" + "<trkseg/>".repeat(GpxParser.MAX_SEGMENTS + 1) + "</trk></gpx>"
        assertTrue(parse(xml).exceptionOrNull()?.message?.contains("segment limit") == true)
    }

    @Test
    fun `counts invalid points toward file-wide budget`() {
        val xml = "<gpx><trk><trkseg>" + "<trkpt/>".repeat(GpxParser.MAX_POINTS + 1) + "</trkseg></trk></gpx>"
        assertTrue(parse(xml).exceptionOrNull()?.message?.contains("point limit") == true)
    }

    @Test
    fun `times are read with an offset, with Z and without a zone as UTC`() {
        val track = GpxParser.parse(
            (
                "<gpx><trk><trkseg>" +
                    "<trkpt lat='1' lon='2'><time>2026-01-01T00:00:00Z</time></trkpt>" +
                    "<trkpt lat='1.1' lon='2'><time>2026-01-01T08:00:10.500+08:00</time></trkpt>" +
                    "<trkpt lat='1.2' lon='2'><time> 2026-01-01T00:00:30 </time></trkpt>" +
                    "</trkseg></trk></gpx>"
                ).toByteArray(),
        ).getOrThrow().single()
        val first = track.points[0].timeMs!!
        assertEquals(listOf(0L, 10_500L, 30_000L), track.points.map { it.timeMs!! - first })
        assertEquals(30_000L, track.recordedMillis())
    }

    @Test
    fun `an unreadable or missing time keeps the points but not the recorded pace`() {
        fun parse(second: String) = GpxParser.parse(
            (
                "<gpx><trk><trkseg><trkpt lat='1' lon='2'><time>2026-01-01T00:00:00Z</time></trkpt>" +
                    "<trkpt lat='1.1' lon='2'>$second</trkpt></trkseg></trk></gpx>"
                ).toByteArray(),
        ).getOrThrow().single()
        for (second in listOf(
            "",
            "<time>yesterday</time>",
            "<time>+999999999-01-01T00:00:00Z</time>",
            "<time>2025-12-31T23:59:59Z</time>",
            "<time>2026-01-01T00:00:00Z</time>",
        )) {
            val track = parse(second)
            assertEquals(2, track.points.size, second)
            assertNull(track.recordedMillis(), second)
        }
    }
}
