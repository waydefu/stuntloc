package dev.stuntloc.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.data.SavedPlaces
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The saved places on Home and in the search page: picking, naming, deleting. */
@RunWith(AndroidJUnit4::class)
class SavedPlacesTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val home = LatLng(25.0478, 121.517)
    private val cafe = LatLng(24.1477, 120.6736)
    private var places by mutableStateOf(SavedPlaces())
    private val ui = HomeUi()
    private val started = mutableListOf<Pair<LatLng, String>>()

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun show(width: Int = 360, height: Int = 780, fontScale: Float = 1f) {
        compose.setContent {
            Screen(width, height, fontScale) {
                HomeScreen(
                    state = MockState.Idle,
                    settings = testSettings().copy(places = places),
                    actions = testActions(startTarget = { point, name -> started += point to name }).copy(
                        saveFavourite = { point, name -> places = places.withFavourite(point, name) },
                        deleteFavourite = { places = places.withoutFavourite(it) },
                        clearRecents = { places = places.copy(recents = emptyList()) },
                    ),
                    ui = ui,
                    placeSearch = noPlaces,
                    onOpenSettings = {},
                )
            }
        }
    }

    @Test
    fun aChipChoosesThePointAndTheStarThenRenamesAndDeletes() {
        places = SavedPlaces().withRecent(cafe, "咖啡店")
        show()
        compose.onNodeWithContentDescription(text(R.string.places_recent_a11y, "咖啡店")).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("home_point", useUnmergedTree = true).assertTextEquals(cafe.format())
        compose.runOnIdle { assertEquals("choosing alone starts and saves nothing", emptyList<Any>(), started) }
        compose.onNodeWithContentDescription(text(R.string.places_star_add)).performClick()
        compose.onNodeWithText(text(R.string.settings_save)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(SavedPlaces().withFavourite(cafe, "咖啡店"), places) }
        compose.onNodeWithContentDescription(text(R.string.places_star_edit)).performClick()
        compose.onNodeWithText(text(R.string.places_delete)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(SavedPlaces(), places) }
        compose.onNodeWithTag("home_main_key").performClick()
        compose.runOnIdle { assertEquals(listOf(cafe to "咖啡店"), started) }
    }

    @Test
    fun pastedCoordinatesAreUsedAndABadPairSaysSo() {
        show()
        compose.onNodeWithTag("home_search").performClick()
        compose.onNodeWithTag("search_field").performTextReplacement("125.0, 121.5")
        compose.onNodeWithText(text(R.string.picker_search)).performClick()
        compose.onNodeWithText(text(R.string.search_out_of_range)).assertIsDisplayed()
        compose.onNodeWithTag("search_field").performTextReplacement("24.1477，120.6736")
        compose.onNodeWithText(text(R.string.search_go_to)).performClick()
        compose.onNodeWithTag("search_field").assertDoesNotExist()
        compose.onNodeWithTag("home_point", useUnmergedTree = true).assertTextEquals(cafe.format())
    }

    @Test
    fun editingWorksUprightAtDoubleFontScale() = editAt(360, 560, 2f)

    @Test
    fun editingWorksOnAPhoneOnItsSide() = editAt(760, 336, 1f)

    @Test
    fun aFullListSaysSoWhereItCanBeSeenOnAPhoneOnItsSide() {
        places = (1..SavedPlaces.MAX_FAVOURITES)
            .fold(SavedPlaces()) { acc, i -> acc.withFavourite(LatLng(25.0 + i / 100.0, 121.0), "f$i") }
        show(width = 760, height = 336)
        compose.onNodeWithContentDescription(text(R.string.places_star_add)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.places_full, SavedPlaces.MAX_FAVOURITES)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(SavedPlaces.MAX_FAVOURITES, places.favourites.size) }
    }

    private fun editAt(width: Int, height: Int, fontScale: Float) {
        places = SavedPlaces().withFavourite(home, "家").withRecent(cafe, "咖啡店")
        show(width, height, fontScale)
        compose.onNodeWithTag("home_search").performClick()
        compose.onNodeWithText(text(R.string.places_clear_recents)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(emptyList<Any>(), places.recents) }
        compose.onNodeWithContentDescription(text(R.string.places_edit_a11y, "家")).performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(text(R.string.settings_save)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.places_delete)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(SavedPlaces(), places) }
    }
}
