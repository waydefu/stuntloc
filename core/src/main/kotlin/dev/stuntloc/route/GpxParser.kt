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
    private const val TRKPT = "trkpt"
    private const val RTEPT = "rtept"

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
        document.documentElement.normalize()

        val tracks = document.elements("trk").mapNotNull { trk ->
            val points = trk.elements(TRKPT).mapNotNull { it.toPoint() }
            if (points.isEmpty()) null else GpxTrack(trk.childText("name"), points)
        }
        if (tracks.isNotEmpty()) return tracks

        // No usable <trk>. Route-planner exports often carry <rte>/<rtept>
        // instead, and a valid file that imports as nothing reads as a bug.
        val routes = document.elements("rte").mapNotNull { rte ->
            val points = rte.elements(RTEPT).mapNotNull { it.toPoint() }
            if (points.isEmpty()) null else GpxTrack(rte.childText("name"), points)
        }
        require(routes.isNotEmpty()) { "no track or route points found" }
        return routes
    }

    /** Returns null for a point we cannot use, so one bad row cannot fail the file. */
    private fun Element.toPoint(): GpxPoint? {
        val lat = getAttribute("lat").toDoubleOrNull() ?: return null
        val lon = getAttribute("lon").toDoubleOrNull() ?: return null
        val position = runCatching { LatLng(lat, lon) }.getOrNull() ?: return null
        return GpxPoint(position, childText("ele")?.toDoubleOrNull())
    }
}

private fun org.w3c.dom.Document.elements(localName: String): List<Element> =
    getElementsByTagNameNS("*", localName).toElementList()

private fun Element.elements(localName: String): List<Element> =
    getElementsByTagNameNS("*", localName).toElementList()

private fun org.w3c.dom.NodeList.toElementList(): List<Element> =
    (0 until length).mapNotNull { item(it) as? Element }

/** First direct child with this local name, trimmed; null when absent or blank. */
private fun Element.childText(localName: String): String? {
    var node: Node? = firstChild
    while (node != null) {
        if (node is Element && node.localName == localName) {
            return node.textContent?.trim()?.takeIf { it.isNotEmpty() }
        }
        node = node.nextSibling
    }
    return null
}
