package dev.stuntloc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
    fun negativeCoordinateFitsAt2xFontOn320dp() {
        val point = LatLng(-25.033, -121.5654)
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2f)) {
                StuntLocTheme {
                    Box(Modifier.width(320.dp)) {
                        CoordTag(point, latest = true, Modifier)
                    }
                }
            }
        }
        val tag = compose.onNodeWithTag("home_coord_tag", useUnmergedTree = true).getUnclippedBoundsInRoot()
        for (piece in listOf("home_coord_lat", "home_coord_lon")) {
            val b = compose.onNodeWithTag(piece, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue("$piece $b leaves the tag $tag", b.left >= tag.left && b.right <= tag.right)
            assertTrue("$piece $b leaves the 320dp column", b.right <= 320.dp)
        }
        compose.onNode(hasContentDescription("${point.formatLat()}, ${point.formatLon()}")).assertExists()
    }
}
