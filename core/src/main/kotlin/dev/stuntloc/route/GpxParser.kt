package dev.stuntloc.route

import dev.stuntloc.geo.LatLng
import dev.stuntloc.io.readAtMost
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.SAXParseException
import org.xml.sax.ext.DefaultHandler2

/**
 * Event-based GPX 1.0/1.1 reader. Retain the byte cap and pre-scan, but never
 * construct a DOM. All accepted points and segments share one file-wide budget.
 * A failure returns no partial routes. Foreign namespaces and extensions do not
 * contribute points. Track segments stay separate and precede route entries.
 */
object GpxParser {
    const val MAX_BYTES = 16 * 1024 * 1024
    const val MAX_POINTS = 200_000
    const val MAX_SEGMENTS = 4_096
    const val MAX_DEPTH = 64
    private const val MAX_ELEMENTS = 1_000_000
    private const val MAX_FIELD_CHARS = 8_192

    private val ALLOWED_NAMESPACES = setOf(
        "http://www.topografix.com/GPX/1/0",
        "http://www.topografix.com/GPX/1/1",
    )

    fun parse(bytes: ByteArray): Result<List<GpxTrack>> = runCatching {
        require(bytes.isNotEmpty()) { "file is empty" }
        require(bytes.size <= MAX_BYTES) { "file is ${bytes.size} bytes, limit is $MAX_BYTES" }
        require(!containsDoctype(bytes)) { "DOCTYPE is not allowed in a GPX file" }
        parseDocument(ByteArrayInputStream(bytes))
    }

    /** Bounded byte snapshot preserves the encoding-aware pre-scan on JVM and Android. */
    fun parse(input: InputStream): Result<List<GpxTrack>> = runCatching {
        val bytes = input.readAtMost(MAX_BYTES + 1)
        require(bytes.size <= MAX_BYTES) { "file exceeds $MAX_BYTES bytes" }
        parse(bytes).getOrThrow()
    }

    /** Conservative pre-scan covers UTF-8, UTF-16 and UTF-32 in either byte order. */
    internal fun containsDoctype(bytes: ByteArray): Boolean {
        val p = "<!DOCTYPE"
        val len = p.length
        val lt = '<'.code.toByte()
        val bang = '!'.code.toByte()
        val n = bytes.size
        val maxStart = n - len
        var i = 0
        while (i <= maxStart) {
            if (bytes[i] == lt) {
                if (bytes[i + 1] == bang && matchesDoctypeTail(bytes, i, 1, p)) return true
                if (i + (len - 1) * 2 < n && bytes[i + 2] == bang && matchesDoctypeTail(bytes, i, 2, p)) return true
                if (i + (len - 1) * 4 < n && bytes[i + 4] == bang && matchesDoctypeTail(bytes, i, 4, p)) return true
            }
            i++
        }
        return false
    }

    private fun matchesDoctypeTail(bytes: ByteArray, start: Int, stride: Int, pattern: String): Boolean {
        for (k in 2 until pattern.length) {
            val b = bytes[start + k * stride].toInt() and 0xFF
            val upper = if (b in 'a'.code..'z'.code) b - 32 else b
            if (upper != pattern[k].code) return false
        }
        return true
    }

    private fun parseDocument(input: InputStream): List<GpxTrack> {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { isXIncludeAware = false }
        }
        val handler = GpxHandler()
        val reader = factory.newSAXParser().xmlReader
        // Mandatory lexical callback: if unsupported, fail closed rather than
        // allow an unverified parser to process internal DTDs.
        reader.setProperty("http://xml.org/sax/properties/lexical-handler", handler)
        reader.contentHandler = handler
        reader.errorHandler = handler
        reader.entityResolver = handler
        reader.parse(InputSource(input))
        return handler.result()
    }

    private enum class Kind { Root, Track, Segment, Route, Point, Name, Elevation, Time, Ignore }

    private class GpxHandler : DefaultHandler2() {
        private val stack = ArrayList<Kind>()
        private val tracks = ArrayList<GpxTrack>()
        private val routes = ArrayList<GpxTrack>()
        private var namespace = ""
        private var elements = 0
        private var pointCount = 0
        private var segmentCount = 0
        private var trackSegments = ArrayList<List<GpxPoint>>()
        private var currentPoints = ArrayList<GpxPoint>()
        private var name: String? = null
        private var nameSeen = false
        private var elevationSeen = false
        private var position: LatLng? = null
        private var elevation: Double? = null
        private var timeSeen = false
        private var time: Long? = null

        /** One unreadable time means the file cannot be replayed by its times, so the rest are not parsed either. */
        private var timesReadable = true
        private var field = StringBuilder()

        override fun startDTD(name: String?, publicId: String?, systemId: String?) {
            throw SAXException("DOCTYPE is not allowed in a GPX file")
        }

        override fun resolveEntity(publicId: String?, systemId: String?): InputSource {
            throw SAXException("External XML entities are not allowed")
        }

        override fun resolveEntity(name: String?, publicId: String?, baseURI: String?, systemId: String?): InputSource {
            throw SAXException("External XML entities are not allowed")
        }

        override fun error(e: SAXParseException) { throw e }
        override fun fatalError(e: SAXParseException) { throw e }

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            require(++elements <= MAX_ELEMENTS) { "XML element limit exceeded" }
            require(stack.size < MAX_DEPTH) { "XML nesting limit exceeded" }
            val parent = stack.lastOrNull()
            val kind = if (parent == null) {
                require(localName == "gpx") { "not a GPX document: root is <$qName>" }
                require(uri.isEmpty() || uri in ALLOWED_NAMESPACES) { "unsupported GPX namespace" }
                namespace = uri
                Kind.Root
            } else if (uri != namespace) {
                Kind.Ignore
            } else when {
                parent == Kind.Root && localName == "trk" -> Kind.Track
                parent == Kind.Root && localName == "rte" -> Kind.Route
                parent == Kind.Track && localName == "trkseg" -> Kind.Segment
                (parent == Kind.Segment && localName == "trkpt") ||
                    (parent == Kind.Route && localName == "rtept") -> Kind.Point
                (parent == Kind.Track || parent == Kind.Route) && localName == "name" && !nameSeen -> Kind.Name
                parent == Kind.Point && localName == "ele" && !elevationSeen -> Kind.Elevation
                parent == Kind.Point && localName == "time" && !timeSeen && timesReadable -> Kind.Time
                else -> Kind.Ignore
            }
            stack.add(kind)
            when (kind) {
                Kind.Track -> {
                    name = null
                    nameSeen = false
                    trackSegments = ArrayList()
                }
                Kind.Segment, Kind.Route -> {
                    require(++segmentCount <= MAX_SEGMENTS) { "GPX segment limit exceeded" }
                    currentPoints = ArrayList()
                    if (kind == Kind.Route) {
                        name = null
                        nameSeen = false
                    }
                }
                Kind.Point -> {
                    require(++pointCount <= MAX_POINTS) { "GPX point limit exceeded" }
                    val lat = attributes.getValue("", "lat")?.toDoubleOrNull()
                    val lon = attributes.getValue("", "lon")?.toDoubleOrNull()
                    position = if (lat != null && lon != null) runCatching { LatLng(lat, lon) }.getOrNull() else null
                    elevation = null
                    elevationSeen = false
                    time = null
                    timeSeen = false
                }
                Kind.Name, Kind.Elevation, Kind.Time -> {
                    if (field.capacity() > MAX_FIELD_CHARS * 2) field = StringBuilder()
                    else field.setLength(0)
                }
                else -> Unit
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            when (stack.lastOrNull()) {
                Kind.Name, Kind.Elevation, Kind.Time -> {
                    require(length <= MAX_FIELD_CHARS - field.length) { "GPX text field limit exceeded" }
                    field.append(ch, start, length)
                }
                else -> Unit
            }
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            when (stack.removeAt(stack.lastIndex)) {
                Kind.Name -> {
                    name = field.toString().trim().takeIf { it.isNotEmpty() }
                    nameSeen = true
                }
                Kind.Elevation -> {
                    elevation = field.toString().trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                    elevationSeen = true
                }
                Kind.Time -> {
                    time = parseTime(field.toString().trim())
                    timeSeen = true
                    if (time == null) timesReadable = false
                }
                Kind.Point -> {
                    position?.let { currentPoints.add(GpxPoint(it, elevation, time)) }
                    position = null
                }
                Kind.Segment -> {
                    if (currentPoints.isNotEmpty()) trackSegments.add(currentPoints)
                    currentPoints = ArrayList()
                }
                Kind.Track -> {
                    val count = trackSegments.size
                    trackSegments.forEachIndexed { index, points ->
                        val label = if (count == 1) name
                            else name?.let { "$it (${index + 1}/$count)" } ?: "(${index + 1}/$count)"
                        tracks.add(GpxTrack(label, points, GpxTrack.Kind.Track))
                    }
                    trackSegments = ArrayList()
                }
                Kind.Route -> {
                    if (currentPoints.isNotEmpty()) routes.add(GpxTrack(name, currentPoints, GpxTrack.Kind.Route))
                    currentPoints = ArrayList()
                }
                else -> Unit
            }
        }

        /** GPX times are UTC; some writers leave the zone out, which then still means UTC. */
        private fun parseTime(text: String): Long? = try {
            OffsetDateTime.parse(text).toInstant().toEpochMilli()
        } catch (_: DateTimeException) {
            try {
                LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()
            } catch (_: DateTimeException) {
                null
            }
        } catch (_: ArithmeticException) {
            null
        }

        fun result(): List<GpxTrack> = (tracks + routes).also {
            require(it.isNotEmpty()) { "no track or route points found" }
        }
    }
}
