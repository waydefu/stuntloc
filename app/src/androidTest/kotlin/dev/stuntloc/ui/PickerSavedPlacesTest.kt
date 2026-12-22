package dev.stuntloc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.data.PlaceSearch
import dev.stuntloc.data.SavedPlaces
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.theme.StuntLocTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The picker's favourites and recents, without a map: only a point picked on this visit can then be saved. */
@RunWith(AndroidJUnit4::class)
class PickerSavedPlacesTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val home = LatLng(25.0478, 121.517)
    private val cafe = LatLng(24.1477, 120.6736)
    private var places by mutableStateOf(SavedPlaces())
    private val targets = mutableListOf<LatLng>()

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun show(widthDp: Int = 360, heightDp: Int = 640, fontScale: Float = 1f) {
        compose.setContent {
            // The asked size whatever the device: the density is chosen so that it fits the width of the test window.
            val widthPx = LocalWindowInfo.current.containerSize.width
            CompositionLocalProvider(LocalDensity provides Density(widthPx / widthDp.toFloat(), fontScale)) {
                StuntLocTheme {
                    Box(Modifier.width(widthDp.dp).height(heightDp.dp)) {
                        PickerScreen(
                            settings = SettingsDefaults.fallback().copy(places = places),
                            mapState = null,
                            placeSearch = PlaceSearch(available = true) { emptyList() },
                            onSetTarget = { point, name -> targets += point; places = places.withRecent(point, name); "t" },
                            onSaveFavourite = { point, name -> places = places.withFavourite(point, name) },
                            onDeleteFavourite = { places = places.withoutFavourite(it) },
                            onClearRecents = { places = places.copy(recents = emptyList()) },
                        )
                    }
                }
            }
        }
    }

    @Test
    fun rowIsThereOnlyWithPlacesAndAnEmptySearchField() {
        show()
        val manage = text(R.string.places_manage_a11y)
        compose.onNodeWithContentDescription(manage).assertDoesNotExist()
        compose.runOnIdle { places = SavedPlaces().withFavourite(home, "家") }
        compose.onNodeWithContentDescription(manage).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("台北")
        compose.onNodeWithContentDescription(manage).assertDoesNotExist()
    }

    @Test
    fun aTapSetsTheTargetAndTheStarThenRenamesAndDeletes() {
        places = SavedPlaces().withRecent(cafe, "咖啡店")
        show(heightDp = 860)
        compose.onNodeWithContentDescription(text(R.string.places_recent_a11y, "咖啡店")).performClick()
        compose.runOnIdle { assertEquals(listOf(cafe), targets) }
        compose.onNodeWithContentDescription(text(R.string.places_star_add)).performClick()
        compose.onNodeWithText(text(R.string.settings_save)).performClick()
        compose.runOnIdle { assertEquals(SavedPlaces().withFavourite(cafe, "咖啡店"), places) }
        compose.onNodeWithContentDescription(text(R.string.places_star_edit)).performClick()
        compose.onNodeWithText(text(R.string.places_delete)).performClick()
        compose.runOnIdle { assertEquals(SavedPlaces(), places) }
    }

    @Test
    fun managingWorksUprightAtDoubleFontScale() = manageAt(360, 560, 2f)

    @Test
    fun managingWorksOnAPhoneOnItsSide() = manageAt(760, 230, 1f)

    @Test
    fun aFullListSaysSoWhereItCanBeSeenOnAPhoneOnItsSide() {
        places = (1..SavedPlaces.MAX_FAVOURITES)
            .fold(SavedPlaces()) { acc, i -> acc.withFavourite(LatLng(25.0 + i / 100.0, 121.0), "f$i") }
            .withRecent(cafe, "咖啡店")
        // 200dp: the star is the last thing that fits, so without a scroll the sentence under it is out of sight.
        show(widthDp = 760, heightDp = 200)
        compose.onNodeWithContentDescription(text(R.string.places_recent_a11y, "咖啡店")).performScrollTo().performClick()
        compose.onNodeWithContentDescription(text(R.string.places_star_add)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.places_full, SavedPlaces.MAX_FAVOURITES)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(SavedPlaces.MAX_FAVOURITES, places.favourites.size) }
    }

    private fun manageAt(widthDp: Int, heightDp: Int, fontScale: Float) {
        places = SavedPlaces().withFavourite(home, "家").withRecent(cafe, "咖啡店")
        show(widthDp, heightDp, fontScale)
        compose.onNodeWithContentDescription(text(R.string.places_favourite_a11y, "家")).performScrollTo().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription(text(R.string.places_manage_a11y)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.places_clear_recents)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(emptyList<Any>(), places.recents) }
        compose.onNodeWithText(text(R.string.places_edit) + " ›").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.settings_save)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.places_delete)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(SavedPlaces(), places) }
    }
}
