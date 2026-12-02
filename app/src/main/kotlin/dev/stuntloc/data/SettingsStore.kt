package dev.stuntloc.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.theme.PanelMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Everything the screens share and that should survive a restart. */
data class Settings(
    val target: LatLng,
    val radiusM: Double,
    val warningRead: Boolean,
    val mapStyleUrl: String,
    val speedKmh: Double,
    val loopRoute: Boolean,
    val panelMode: PanelMode,
)

object SettingsDefaults {
    /** Taipei 101 — the placeholder until the user picks a point. */
    val TARGET = LatLng(25.0339, 121.5645)
    const val RADIUS_M = 50.0

    /**
     * OpenFreeMap: no key, no registration, no request limit. It is donation-funded with no SLA, which is why it
     * is a setting rather than a constant — see DESIGN.md §7.
     */
    const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

    /** Walking pace. */
    const val SPEED_KMH = 5.0
}

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {

    val settings: Flow<Settings> = context.dataStore.data.map { it.toSettings() }

    suspend fun setTarget(target: LatLng) = context.dataStore.edit {
        it[TARGET_LAT] = target.lat
        it[TARGET_LON] = target.lon
    }

    suspend fun setRadius(metres: Double) = context.dataStore.edit { it[RADIUS] = metres }
    suspend fun setWarningRead(read: Boolean) = context.dataStore.edit { it[WARNING_READ] = read }
    suspend fun setMapStyleUrl(url: String) = context.dataStore.edit { it[MAP_STYLE] = url }
    suspend fun setSpeedKmh(kmh: Double) = context.dataStore.edit { it[SPEED] = kmh }
    suspend fun setLoopRoute(loop: Boolean) = context.dataStore.edit { it[LOOP] = loop }
    suspend fun setPanelMode(mode: PanelMode) = context.dataStore.edit { it[PANEL_MODE] = mode.name }

    private fun Preferences.toSettings(): Settings {
        // A stored coordinate that no longer validates (hand-edited file, older build) falls back rather than
        // crashing every screen that reads settings.
        val target = runCatching {
            LatLng(this[TARGET_LAT] ?: SettingsDefaults.TARGET.lat, this[TARGET_LON] ?: SettingsDefaults.TARGET.lon)
        }.getOrDefault(SettingsDefaults.TARGET)

        return Settings(
            target = target,
            radiusM = this[RADIUS] ?: SettingsDefaults.RADIUS_M,
            warningRead = this[WARNING_READ] ?: false,
            mapStyleUrl = this[MAP_STYLE] ?: SettingsDefaults.MAP_STYLE_URL,
            speedKmh = this[SPEED] ?: SettingsDefaults.SPEED_KMH,
            loopRoute = this[LOOP] ?: false,
            panelMode = PanelMode.entries.firstOrNull { it.name == this[PANEL_MODE] } ?: PanelMode.System,
        )
    }

    private companion object {
        val TARGET_LAT = doublePreferencesKey("target_lat")
        val TARGET_LON = doublePreferencesKey("target_lon")
        val RADIUS = doublePreferencesKey("radius_m")
        val WARNING_READ = booleanPreferencesKey("warning_read")
        val MAP_STYLE = stringPreferencesKey("map_style_url")
        val SPEED = doublePreferencesKey("speed_kmh")
        val LOOP = booleanPreferencesKey("loop_route")
        val PANEL_MODE = stringPreferencesKey("panel_mode")
    }
}
