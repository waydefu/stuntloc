package dev.stuntloc.data

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import dev.stuntloc.geo.LatLng
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SavedPlacesTest {
    private fun point(i: Int) = LatLng(25.0 + i / 100.0, 121.0)
    private fun recents(vararg names: String) = names.toList()
    private val SavedPlaces.recentNames get() = this.recents.map { it.label }
    private val SavedPlaces.favouriteNames get() = favourites.map { it.label }

    private fun full() = (1..SavedPlaces.MAX_FAVOURITES).fold(SavedPlaces()) { acc, i -> acc.withFavourite(point(i), "f$i") }

    @Test
    fun `recents are newest first, five at most, and a repeat moves to the front`() {
        var places = SavedPlaces()
        for (i in 1..6) places = places.withRecent(point(i), "r$i")
        assertEquals(recents("r6", "r5", "r4", "r3", "r2"), places.recentNames)
        places = places.withRecent(point(4), "r4")
        assertEquals(recents("r4", "r6", "r5", "r3", "r2"), places.recentNames)
    }

    @Test
    fun `points are the same when the six decimals shown are the same`() {
        val places = SavedPlaces().withRecent(LatLng(25.0339, 121.5645), "a").withRecent(LatLng(25.0339004, 121.5644996), "b")
        assertEquals(recents("b"), places.recentNames)
        assertEquals(2, places.withRecent(LatLng(25.033901, 121.5645), "c").recents.size)
        assertEquals(1, SavedPlaces().withRecent(LatLng(0.0, 0.0), "a").withRecent(LatLng(-0.0000001, -0.0), "b").recents.size)
    }

    @Test
    fun `setting a named point again by its coordinate keeps the name`() {
        val p = LatLng(25.0339, 121.5645)
        val places = SavedPlaces().withRecent(p, "台北101").withRecent(p, p.format())
        assertEquals(recents("台北101"), places.recentNames)
        assertEquals("台北101", places.nameAt(p))
        assertNull(SavedPlaces().withRecent(p, p.format()).nameAt(p))
        assertEquals(p.format(), SavedPlaces().withRecent(p, p.format()).recents.single().label)
    }

    @Test
    fun `a favourite is never listed among the recents`() {
        val p = point(1)
        val saved = SavedPlaces().withRecent(p, "a").withRecent(point(2), "b").withFavourite(p, "家")
        assertEquals(recents("b"), saved.recentNames)
        assertSame(saved, saved.withRecent(p, "a"))
        // Deleting means gone, not moved to the other list.
        val deleted = saved.withoutFavourite(p)
        assertTrue(deleted.favourites.isEmpty())
        assertEquals(recents("b"), deleted.recentNames)
    }

    @Test
    fun `favourites keep their order, renaming one does not move it, and the twenty-first is refused`() {
        val full = full()
        assertTrue(full.full)
        assertEquals((1..20).map { "f$it" }, full.favouriteNames)
        assertSame(full, full.withFavourite(point(21), "f21"))
        val renamed = full.withFavourite(point(2), "改名")
        assertEquals(listOf("f1", "改名", "f3"), renamed.favouriteNames.take(3))
        assertEquals(20, renamed.favourites.size)
        assertFalse(full.withoutFavourite(point(1)).full)
    }

    @Test
    fun `names are one short line and an empty one shows the coordinate`() {
        fun name(raw: String) = SavedPlaces().withFavourite(point(1), raw).favourites.single()
        assertEquals("a b", name("  a\nb\u0000 ").name)
        assertEquals(point(1).format(), name("  \n").label)
        assertEquals(SavedPlaces.MAX_NAME_LENGTH, name("字".repeat(60)).name.length)
        // 39 letters and an emoji of two chars: the emoji goes whole instead of leaving half of it.
        assertEquals("a".repeat(39), name("a".repeat(39) + "\uD83D\uDE00").name)
    }

    @Test
    fun `what is written is read back exactly`() {
        val places = SavedPlaces()
            .withFavourite(LatLng(25.033912345678, -121.5), "公司, 3 樓")
            .withFavourite(LatLng(-90.0, 180.0), "")
            .withRecent(point(3), "c")
        assertEquals(places to false, decodeSavedPlaces(encodePlaces(places.favourites), encodePlaces(places.recents)))
        assertEquals(SavedPlaces() to false, decodeSavedPlaces(null, null))
        assertEquals(SavedPlaces() to false, decodeSavedPlaces("", ""))
    }

    @Test
    fun `lines that cannot be read are left out and the others stay`() {
        val good = "25.0,121.0,好的"
        for (bad in listOf("garbage", "", "95.0,121.0,x", "25.0,181.0,x", "NaN,121.0,x", "x,121.0,x", "25.0,12")) {
            val (places, dropped) = decodeSavedPlaces("$bad\n$good", null)
            assertEquals(listOf("好的"), places.favouriteNames, "line=$bad")
            assertTrue(dropped, "line=$bad")
        }
    }

    @Test
    fun `stored lists over the limits or with repeats are cut back`() {
        fun lines(range: IntRange) = encodePlaces(range.map { SavedPlace(point(it), "p$it") })
        val (cut, cutDropped) = decodeSavedPlaces(lines(1..25), lines(31..40))
        assertEquals((1..20).map { "p$it" }, cut.favouriteNames)
        assertEquals((31..35).map { "p$it" }, cut.recentNames)
        assertTrue(cutDropped)
        val (once, onceDropped) = decodeSavedPlaces(lines(1..1) + "\n" + lines(1..1), lines(1..2))
        assertEquals(listOf("p1"), once.favouriteNames)
        assertEquals(listOf("p2"), once.recentNames)
        assertTrue(onceDropped)
    }

    private fun store(stored: AtomicReference<Preferences>) = SettingsStore(
        data = flowOf(stored.get()),
        writePrefs = { block ->
            val mutable = stored.get().toMutablePreferences()
            block(mutable)
            stored.set(mutable.toPreferences())
        },
    )

    @Test
    fun `setting the target adds the recent point in the same write`(): Unit = runBlocking {
        // An upgrade: the settings of an older version, which has no places.
        val stored = AtomicReference(preferencesOf(SettingsKeys.SPEED to 7.0))
        assertEquals(SavedPlaces(), stored.get().toValidatedSettings().places)
        assertNull(stored.get().toValidatedSettings().loadIssue)
        val store = store(stored)
        assertTrue(store.setTarget(point(1), "a").isSuccess)
        assertTrue(store.setTarget(point(2), "b").isSuccess)
        val settings = stored.get().toValidatedSettings()
        assertEquals(point(2), settings.target)
        assertEquals(recents("b", "a"), settings.places.recentNames)
        assertEquals(7.0, settings.speedKmh)
        assertNull(settings.loadIssue)
    }

    @Test
    fun `saving, renaming, deleting and clearing go through the store`(): Unit = runBlocking {
        val stored = AtomicReference(preferencesOf())
        val store = store(stored)
        fun places() = stored.get().toValidatedSettings().places
        store.setTarget(point(1), "a")
        store.setTarget(point(2), "b")
        assertTrue(store.saveFavourite(point(1), "家").isSuccess)
        assertEquals(listOf("家") to listOf("b"), places().favouriteNames to places().recentNames)
        assertTrue(store.saveFavourite(point(1), "公司").isSuccess)
        assertEquals(listOf("公司"), places().favouriteNames)
        assertTrue(store.clearRecents().isSuccess)
        assertTrue(places().recents.isEmpty())
        assertEquals(listOf("公司"), places().favouriteNames)
        assertTrue(store.deleteFavourite(point(1)).isSuccess)
        assertTrue(places().isEmpty)
        assertNull(stored.get().toValidatedSettings().loadIssue)
    }

    @Test
    fun `an edit starts from the disk, not from the empty lists a failed read shows`(): Unit = runBlocking {
        val stored = AtomicReference(preferencesOf(SettingsKeys.FAVOURITE_PLACES to encodePlaces(full().favourites)))
        val store = SettingsStore(
            data = flow { throw IOException("read") },
            writePrefs = { block -> stored.set(stored.get().toMutablePreferences().also(block).toPreferences()) },
        )
        assertTrue(store.settings.first().places.isEmpty)
        store.setTarget(point(30), "r")
        assertEquals(20, stored.get().toValidatedSettings().places.favourites.size)
    }

    @Test
    fun `damaged places are reported and leave the other settings alone`() {
        val settings = preferencesOf(
            SettingsKeys.SPEED to 7.0,
            SettingsKeys.FAVOURITE_PLACES to "25.0,121.0,a\n###",
        ).toValidatedSettings()
        assertEquals(listOf("a"), settings.places.favouriteNames)
        assertEquals(7.0, settings.speedKmh)
        assertEquals(SettingsIssue.RecoveredInvalidFields, settings.loadIssue)
    }

    @Test
    fun `a places write that fails is reported`(): Unit = runBlocking {
        val store = SettingsStore(data = flowOf(preferencesOf()), writePrefs = { throw IOException("disk full") })
        assertTrue(store.saveFavourite(point(1), "a").isFailure)
        assertTrue(store.deleteFavourite(point(1)).isFailure)
        assertTrue(store.clearRecents().isFailure)
    }
}
