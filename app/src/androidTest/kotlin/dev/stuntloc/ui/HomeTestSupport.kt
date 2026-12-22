package dev.stuntloc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.stuntloc.data.PlaceSearch
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.ui.RouteStart
import dev.stuntloc.ui.StuntActions
import dev.stuntloc.ui.theme.StuntLocTheme

/** The console's actions, doing nothing but what a test asks to see. */
internal fun testActions(
    startTarget: (LatLng, String) -> Unit = { _, _ -> },
    startPoint: (LatLng, MockSource) -> Unit = { _, _ -> },
    startRoute: (RouteStart) -> Unit = {},
    stop: () -> Unit = {},
    setTarget: (LatLng, String) -> Unit = { _, _ -> },
) = StuntActions(
    startTarget = startTarget,
    startPoints = { points, source, _, _, _ -> startPoint(points.single(), source) },
    startRoute = startRoute,
    stop = stop,
    requestPermission = {},
    openLocationSettings = {},
    openDevOptions = {},
    allowBackground = {},
    allowNotifications = {},
    setTarget = { point, name -> setTarget(point, name); "token" },
    setRadius = { "token" },
    setMapStyleUrl = { "token" },
    setGlowLevel = {},
    setSpeedKmh = {},
    setLoopRoute = {},
    saveAboutCopyBag = {},
)

internal fun testSettings(): Settings = SettingsDefaults.fallback().copy(
    mapStyleUrl = "http://invalid", // never loads: the tests need no network
    acknowledgedNoticeVersion = SettingsDefaults.CURRENT_NOTICE_VERSION,
    warningRead = true,
)

internal val noPlaces = PlaceSearch(available = true) { emptyList() }

/** [width] x [height] dp whatever the device: the density is chosen so that it fits the width of the test window. */
@Composable
internal fun Screen(width: Int, height: Int, fontScale: Float = 1f, content: @Composable () -> Unit) {
    val widthPx = LocalWindowInfo.current.containerSize.width
    CompositionLocalProvider(LocalDensity provides Density(widthPx / width.toFloat(), fontScale)) {
        StuntLocTheme { Box(Modifier.width(width.dp).height(height.dp)) { content() } }
    }
}
