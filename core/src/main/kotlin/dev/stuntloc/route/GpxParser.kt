package dev.stuntloc.route

import dev.stuntloc.geo.LatLng
import dev.stuntloc.io.readAtMost
import java.io.ByteArrayInputStream
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * Reads GPX 1.1 track data.
 *
 * Uses `javax.xml.parsers` (DOM) rather than `XmlPullParser` because DOM is
 * present on both Android and a plain JVM, so this parser is testable without
 * the Android SDK and without a test-only XML dependency. DOM holds the whole
 * document in memory, which is why [MAX_BYTES] exists.
 *
 * GPX files are user-supplied input, so everything here treats them as
 * untrusted: DOCTYPE declarations are rejected outright (XXE), size is capped,
 * and malformed points are skipped rather than failing the import.
 */
object GpxParser {

    /**
     * Largest file accepted. A recorded track of 100k points is well under
     * 10 MB; anything past this is either not a route or is trying to
     * exhaust memory through the DOM tree.
     */
    const val MAX_BYTES: Int = 16 * 1024 * 1024

    /** Lat/lon is all GPX 1.1 requires on a track point. */
    private const val TRKSEG = "trkseg"
    private const val TRKPT = "trkpt"
    private const val RTEPT = "rtept"

    private val ALLOWED_NAMESPACES = setOf(
        "http://www.topografix.com/GPX/1/0",
        "http://www.topografix.com/GPX/1/1",
    )

    fun parse(bytes: ByteArray): Result<List<GpxTrack>> = runCatching {
        require(bytes.isNotEmpty()) { "file is empty" }
        require(bytes.size <= MAX_BYTES) {
            "file is ${bytes.size} bytes, limit is $MAX_BYTES"
        }
        require(!containsDoctype(bytes)) { "DOCTYPE is not allowed in a GPX file" }
        parseDocument(ByteArrayInputStream(bytes))
    }

    /** Reads at most [MAX_BYTES] + 1 to detect oversize without buffering it all. */
    fun parse(input: InputStream): Result<List<GpxTrack>> = runCatching {
        val bytes = input.readAtMost(MAX_BYTES + 1)
        require(bytes.size <= MAX_BYTES) { "file exceeds $MAX_BYTES bytes" }
        parse(bytes).getOrThrow()
    }

    /**
     * DOCTYPE check done by us, before any parser sees the bytes. The JVM's Xerces
     * also refuses it via a feature flag below, but Android's DocumentBuilderFactory
     * throws on that flag (it supports only the namespace and validation features),
     * which made every import fail on the device. Stride 2 covers UTF-16 in either
     * byte order. shortcut: UTF-32 files are not scanned; Android's parser does not
     * read UTF-32 anyway, revisit if it ever does.
     */
    internal fun containsDoctype(bytes: ByteArray): Boolean {
        val p = "<!DOCTYPE"
        for (stride in 1..2) {
            for (start in 0 until stride) {
                var i = start
                while (i + (p.length - 1) * stride < bytes.size) {
                    if (p.indices.all { k -> bytes[i + k * stride].toInt().toChar().uppercaseChar() == p[k] }) return true
                    i += stride
                }
            }
        }
        return false
    }

    private fun parseDocument(input: InputStream): List<GpxTrack> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            // Second line of defence behind containsDoctype(). Xerces (JVM) knows these;
            // Android's factory throws on any of them, so each is best-effort. Android's
            // parser (KXml) never fetches external entities, and containsDoctype() keeps
            // internal entity expansion (billion laughs) out.
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            // Off by default; Android's factory throws UnsupportedOperationException on the setter.
            runCatching { isXIncludeAware = false }
            isExpandEntityReferences = false
            // Wildcard namespace lookups below need this; it also makes files
            // that use a prefix (gpx:trkpt) parse the same as those that don't.
            isNamespaceAware = true
        }

        val document = factory.newDocumentBuilder().parse(input)
        val root = document.documentElement
        root.normalize()

        require(root.localName == "gpx") { "not a GPX document: root is <${root.tagName}>" }
        val ns = root.namespaceURI?.takeIf { it.isNotEmpty() }
        require(ns == null || ns in ALLOWED_NAMESPACES) { "unsupported GPX namespace: $ns" }

        val tracks = root.elements(ns, "trk").flatMap { trk ->
            val trackName = trk.childText(ns, "name")
            val nonEmptySegs = trk.elements(ns, TRKSEG).mapNotNull { seg ->
                seg.elements(ns, TRKPT).mapNotNull { it.toPoint(ns) }.takeIf { it.isNotEmpty() }
            }
            when (nonEmptySegs.size) {
                0 -> emptyList()
                1 -> listOf(GpxTrack(trackName, nonEmptySegs[0], GpxTrack.Kind.Track))
                else -> nonEmptySegs.mapIndexed { idx, points ->
                    val segName = trackName?.let { "$it (${idx + 1}/${nonEmptySegs.size})" }
                        ?: "(${idx + 1}/${nonEmptySegs.size})"
                    GpxTrack(segName, points, GpxTrack.Kind.Track)
                }
            }
        }

        // Preserve both <trk> and <rte> entries in mixed GPX files.
        val routes = root.elements(ns, "rte").mapNotNull { rte ->
            val points = rte.elements(ns, RTEPT).mapNotNull { it.toPoint(ns) }
            if (points.isEmpty()) null else GpxTrack(rte.childText(ns, "name"), points, GpxTrack.Kind.Route)
        }

        val result = tracks + routes
        require(result.isNotEmpty()) { "no track or route points found" }
        return result
    }

    /** Returns null for a point we cannot use, so one bad row cannot fail the file. */
    private fun Element.toPoint(ns: String?): GpxPoint? {
        val lat = getAttribute("lat").toDoubleOrNull() ?: return null
        val lon = getAttribute("lon").toDoubleOrNull() ?: return null
        val position = runCatching { LatLng(lat, lon) }.getOrNull() ?: return null
        val ele = childText(ns, "ele")?.toDoubleOrNull()?.takeIf { it.isFinite() }
        return GpxPoint(position, ele)
    }
}

private fun Element.elements(ns: String?, localName: String): List<Element> =
    getElementsByTagNameNS(ns, localName).toElementList()

private fun org.w3c.dom.NodeList.toElementList(): List<Element> =
    (0 until length).mapNotNull { item(it) as? Element }

/** First direct child with this namespace and local name, trimmed; null when absent or blank. */
private fun Element.childText(ns: String?, localName: String): String? {
    var node: Node? = firstChild
    while (node != null) {
        if (node is Element && node.localName == localName && node.namespaceURI?.takeIf { it.isNotEmpty() } == ns) {
            return node.textContent?.trim()?.takeIf { it.isNotEmpty() }
        }
        node = node.nextSibling
    }
    return null
}
