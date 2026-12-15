package dev.stuntloc.data

import dev.stuntloc.geo.LatLng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Issue #60: a geocoder result is titled by a place name, never by a bare house number. */
class PlaceNameTest {
    private val at = LatLng(25.0841, 121.5446)
    private val line = "104台灣台北市中山區大直街70號"

    @Test
    fun `a house-number feature name gives way to what was searched`() {
        val p = placeFrom("實踐大學", "70號", null, "70號", line, at)
        assertEquals("實踐大學", p.name)
        assertEquals(line, p.detail)
    }

    @Test
    fun `a real landmark name is kept`() {
        val p = placeFrom("101", "台北101", null, "7號", "110台灣台北市信義區信義路五段7號", at)
        assertEquals("台北101", p.name)
        assertEquals("110台灣台北市信義區信義路五段7號", p.detail)
    }

    @Test
    fun `premises is used when the feature name is only a number`() {
        val p = placeFrom("實踐", "70", "實踐大學台北校區", null, line, at)
        assertEquals("實踐大學台北校區", p.name)
    }

    @Test
    fun `a feature name equal to the house number field is not a title even without 號`() {
        assertEquals("淡水老街", placeFrom("淡水老街", "A12", null, "A12", "251新北市淡水區中正路A12", at).name)
    }

    @Test
    fun `a feature name repeating the address line falls back to the query, address kept below`() {
        val p = placeFrom("大直街70號", line, null, "70號", line, at)
        assertEquals("大直街70號", p.name)
        assertEquals(line, p.detail)
    }

    @Test
    fun `blank fields fall back to the query, then the address, then the coordinates`() {
        assertEquals("淡水老街", placeFrom("淡水老街", " ", "", null, null, at).name)
        val onlyLine = placeFrom("  ", null, null, null, line, at)
        assertEquals(line, onlyLine.name)
        assertEquals("", onlyLine.detail)
        assertEquals(at.format(), placeFrom("", null, null, null, null, at).name)
    }

    @Test
    fun `house numbers are recognised, names are not`() {
        for (n in listOf(
            "70號", "70", "No. 70", "no.70", "#70", "12巷3弄5號", "5之1號", "5-1號", "70號3樓", "70号",
            "70號之1", "70號3樓之1", "70號B1", "70A號", "70番地", "3F", "5樓", "B1F", "７０號", "70　號", "70\t號",
            "５－１號", "３Ｆ", "７０Ａ號", "Ｎｏ．７０", "＃７０", "B1", "b2",
        )) {
            assertTrue(looksLikeHouseNumber(n), n)
        }
        for (n in listOf(
            "台北101", "實踐大學", "7-ELEVEN", "101大樓", "淡水老街", "",
            "3M", "3C", "5G", "4K", "24H", "7A", "70b", "A1", "３Ｍ", "1號倉庫", "2號出口", "3號線",
        )) {
            assertFalse(looksLikeHouseNumber(n), n)
        }
    }
}
