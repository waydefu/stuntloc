package dev.stuntloc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.theme.StuntLocTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Issue #39: at 2× font on a 320dp phone the coordinate under the dot wraps instead of losing the longitude's last
 * digits. Checked on layout bounds, not semantics: the tag's description is whole even when its text is cut.
 */
@RunWith(AndroidJUnit4::class)
class HomeCoordLargeFontTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun negativeCoordinateFitsAt2xFontOn320dpAndStaysBelowTheDot() {
        val point = LatLng(-25.033, -121.5654)
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2f)) {
                StuntLocTheme {
                    // The compact map: 320dp wide, 200dp tall, dot at its centre.
                    Box(Modifier.size(320.dp, 200.dp)) {
                        CoordTag(point, latest = true, Modifier.belowMapCentre())
                    }
                }
            }
        }
        val tag = compose.onNodeWithTag("home_coord_tag", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val lat = compose.onNodeWithTag("home_coord_lat", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val lon = compose.onNodeWithTag("home_coord_lon", useUnmergedTree = true).getUnclippedBoundsInRoot()
        for (b in listOf(lat, lon)) {
            assertTrue("$b leaves the tag $tag", b.left >= tag.left && b.right <= tag.right)
            assertTrue("$b leaves the 320dp map", b.right <= 320.dp)
        }
        // Bounds alone pass even when a row is squeezed and its last digits get no width: both numbers are 11
        // monospace characters, 0.6em each at 12sp x 2 = 158.4dp, so each must keep (nearly) all of that.
        assertTrue("lat squeezed: ${lat.width}", lat.width >= 150.dp)
        assertTrue("lon squeezed: ${lon.width}", lon.width >= 150.dp)
        // Dot at y = 100dp with an 8dp rim: the tag, however many rows it wraps to, starts below it.
        assertTrue("tag $tag covers the dot", tag.top >= 108.dp)
        compose.onNode(hasContentDescription("${point.formatLat()}, ${point.formatLon()}")).assertExists()
    }
}
