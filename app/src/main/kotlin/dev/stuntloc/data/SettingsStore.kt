package dev.stuntloc.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.stuntloc.geo.EDGE_MARGIN_METRES
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.theme.GlowLevel
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update

enum class SettingsIssue {
    ReadIoError,
    RecoveredInvalidFields,
}

/** Everything the screens share and that should survive a restart. */
data class Settings(
    val target: LatLng,
    val radiusM: Double,
    val warningRead: Boolean,
    val mapStyleUrl: String,
    val speedKmh: Double,
    val loopRoute: Boolean,
    val glowLevel: GlowLevel,
    val loadIssue: SettingsIssue? = null,
    val acknowledgedNoticeVersion: Int = 0,
    val legacyWarningRead: Boolean = false,
    val aboutCopyBagRaw: String? = null,
    val places: SavedPlaces = SavedPlaces(),
)

object SettingsDefaults {
    const val CURRENT_NOTICE_VERSION = 1

    /** Taipei 101 — the placeholder until the user picks a point. */
    val TARGET = LatLng(25.0339, 121.5645)
    const val RADIUS_M = 50.0
    const val MAX_RADIUS_M = 1_000_000.0

    /**
     * OpenFreeMap: no key, no registration, no request limit. It is donation-funded with no SLA, which is why it
     * is a setting rather than a constant — see DESIGN.md §7.
     */
    const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

    /** Walking pace. */
    const val SPEED_KMH = 5.0
    const val MAX_SPEED_KMH = 1_000.0

    fun fallback(issue: SettingsIssue? = null): Settings = Settings(
        target = TARGET,
        radiusM = RADIUS_M,
        warningRead = false,
        mapStyleUrl = MAP_STYLE_URL,
        speedKmh = SPEED_KMH,
        loopRoute = false,
        glowLevel = GlowLevel.Standard,
        loadIssue = issue,
        acknowledgedNoticeVersion = 0,
        legacyWarningRead = false,
        aboutCopyBagRaw = null,
    )
}

internal object SettingsKeys {
    val TARGET_LAT = doublePreferencesKey("target_lat")
    val TARGET_LON = doublePreferencesKey("target_lon")
    val RADIUS = doublePreferencesKey("radius_m")
    val WARNING_READ = booleanPreferencesKey("warning_read")
    val ACKNOWLEDGED_NOTICE_VERSION = intPreferencesKey("acknowledged_notice_version")
    val ABOUT_COPY_BAG_V1 = stringPreferencesKey("about_copy_bag_v1")
    val MAP_STYLE = stringPreferencesKey("map_style_url")
    val SPEED = doublePreferencesKey("speed_kmh")
    val LOOP = booleanPreferencesKey("loop_route")
    val GLOW_LEVEL = stringPreferencesKey("glow_level")
    val FAVOURITE_PLACES = stringPreferencesKey("favourite_places_v1")
    val RECENT_PLACES = stringPreferencesKey("recent_places_v1")
}

internal fun isValidRadiusM(metres: Double): Boolean =
    metres.isFinite() && metres > EDGE_MARGIN_METRES && metres <= SettingsDefaults.MAX_RADIUS_M

internal fun isValidSpeedKmh(kmh: Double): Boolean =
    kmh.isFinite() && kmh > 0.0 && kmh <= SettingsDefaults.MAX_SPEED_KMH

internal fun Preferences.toValidatedSettings(): Settings {
    var recovered = false

    val rawLat = this[SettingsKeys.TARGET_LAT]
    val rawLon = this[SettingsKeys.TARGET_LON]
    val target = when {
        rawLat == null && rawLon == null -> SettingsDefaults.TARGET
        rawLat != null && rawLon != null -> runCatching { LatLng(rawLat, rawLon) }.getOrElse {
            recovered = true
            SettingsDefaults.TARGET
        }
        else -> {
            recovered = true
            SettingsDefaults.TARGET
        }
    }

    val rawRadius = this[SettingsKeys.RADIUS]
    val radiusM = when {
        rawRadius == null -> SettingsDefaults.RADIUS_M
        isValidRadiusM(rawRadius) -> rawRadius
        else -> {
            recovered = true
            SettingsDefaults.RADIUS_M
        }
    }

    val rawSpeed = this[SettingsKeys.SPEED]
    val speedKmh = when {
        rawSpeed == null -> SettingsDefaults.SPEED_KMH
        isValidSpeedKmh(rawSpeed) -> rawSpeed
        else -> {
            recovered = true
            SettingsDefaults.SPEED_KMH
        }
    }

    val rawStyle = this[SettingsKeys.MAP_STYLE]
    val mapStyleUrl = when (rawStyle) {
        null -> SettingsDefaults.MAP_STYLE_URL
        else -> when (val validation = MapStyleLoader.validateUrl(rawStyle)) {
            is MapStyleLoader.UrlValidation.Valid -> validation.url
            MapStyleLoader.UrlValidation.CleartextHttp,
            is MapStyleLoader.UrlValidation.InvalidFormat,
            -> {
                recovered = true
                SettingsDefaults.MAP_STYLE_URL
            }
        }
    }

    val rawGlowLevel = this[SettingsKeys.GLOW_LEVEL]
    val glowLevel = when (rawGlowLevel) {
        null -> GlowLevel.Standard
        else -> GlowLevel.entries.firstOrNull { it.name == rawGlowLevel } ?: run {
            recovered = true
            GlowLevel.Standard
        }
    }

    val rawLegacyWarningRead = this[SettingsKeys.WARNING_READ] ?: false
    val rawNoticeVersion = this[SettingsKeys.ACKNOWLEDGED_NOTICE_VERSION]
    val legacyWarningRead = rawLegacyWarningRead && rawNoticeVersion == null
    val acknowledgedNoticeVersion = when {
        rawNoticeVersion == null -> 0
        rawNoticeVersion < 0 -> {
            recovered = true
            0
        }
        else -> rawNoticeVersion
    }

    val (places, placesDropped) = decodeSavedPlaces(this[SettingsKeys.FAVOURITE_PLACES], this[SettingsKeys.RECENT_PLACES])
    if (placesDropped) recovered = true

    return Settings(
        target = target,
        radiusM = radiusM,
        warningRead = acknowledgedNoticeVersion >= SettingsDefaults.CURRENT_NOTICE_VERSION,
        mapStyleUrl = mapStyleUrl,
        speedKmh = speedKmh,
        loopRoute = this[SettingsKeys.LOOP] ?: false,
        glowLevel = glowLevel,
        loadIssue = if (recovered) SettingsIssue.RecoveredInvalidFields else null,
        acknowledgedNoticeVersion = acknowledgedNoticeVersion,
        legacyWarningRead = legacyWarningRead,
        aboutCopyBagRaw = this[SettingsKeys.ABOUT_COPY_BAG_V1]?.takeIf { it.isNotBlank() },
        places = places,
    )
}

private fun Flow<Preferences>.toValidatedSettingsFlow(retryEpoch: StateFlow<Long>): Flow<Settings> =
    map { it.toValidatedSettings() }
        .retryWhen { cause, _ ->
            if (cause is IOException) {
                Log.w("SettingsStore", "failed to read settings (${cause.javaClass.simpleName}), using defaults")
                val epochBefore = retryEpoch.value
                emit(SettingsDefaults.fallback(SettingsIssue.ReadIoError))
                retryEpoch.first { it > epochBefore }
                true
            } else {
                false
            }
        }

private val Context.dataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsStore internal constructor(
    data: Flow<Preferences>,
    private val writePrefs: suspend ((MutablePreferences) -> Unit) -> Unit,
) {
    private val retryEpoch = MutableStateFlow(0L)
    val settings: Flow<Settings> = data.toValidatedSettingsFlow(retryEpoch)

    constructor(context: Context) : this(
        data = context.dataStore.data,
        writePrefs = { block -> context.dataStore.edit { block(it) } },
    )

    fun retryRead() {
        retryEpoch.update { it + 1L }
    }

    /** The target and its place among the recent points go to disk together: both are there, or neither. */
    suspend fun setTarget(target: LatLng, name: String = ""): Result<Unit> = editSafely {
        it[SettingsKeys.TARGET_LAT] = target.lat
        it[SettingsKeys.TARGET_LON] = target.lon
        it.editPlaces { withRecent(target, name) }
    }

    suspend fun saveFavourite(position: LatLng, name: String): Result<Unit> =
        editSafely { it.editPlaces { withFavourite(position, name) } }

    suspend fun deleteFavourite(position: LatLng): Result<Unit> =
        editSafely { it.editPlaces { withoutFavourite(position) } }

    suspend fun clearRecents(): Result<Unit> =
        editSafely { it.editPlaces { copy(recents = emptyList()) } }

    suspend fun setRadius(metres: Double): Result<Unit> {
        if (!isValidRadiusM(metres)) {
            return Result.failure(IllegalArgumentException("invalid radius: $metres"))
        }
        return editSafely { it[SettingsKeys.RADIUS] = metres }
    }

    suspend fun setWarningRead(read: Boolean): Result<Unit> =
        editSafely {
            it[SettingsKeys.WARNING_READ] = read
            if (!read) {
                it[SettingsKeys.ACKNOWLEDGED_NOTICE_VERSION] = 0
            }
        }

    suspend fun acceptNotice(version: Int = SettingsDefaults.CURRENT_NOTICE_VERSION): Result<Unit> {
        if (version < 0) {
            return Result.failure(IllegalArgumentException("invalid notice version: $version"))
        }
        return editSafely {
            it[SettingsKeys.ACKNOWLEDGED_NOTICE_VERSION] = version
            it[SettingsKeys.WARNING_READ] = true
        }
    }

    suspend fun saveAboutCopyBag(serialized: String): Result<Unit> =
        editSafely { it[SettingsKeys.ABOUT_COPY_BAG_V1] = serialized }

    suspend fun setMapStyleUrl(url: String): Result<Unit> {
        val normalized = when (val validation = MapStyleLoader.validateUrl(url)) {
            is MapStyleLoader.UrlValidation.Valid -> validation.url
            MapStyleLoader.UrlValidation.CleartextHttp ->
                return Result.failure(IllegalArgumentException("cleartext http style URL is not allowed"))
            is MapStyleLoader.UrlValidation.InvalidFormat ->
                return Result.failure(IllegalArgumentException("invalid style URL: ${validation.reason}"))
        }
        return editSafely { it[SettingsKeys.MAP_STYLE] = normalized }
    }

    suspend fun setSpeedKmh(kmh: Double): Result<Unit> {
        if (!isValidSpeedKmh(kmh)) {
            return Result.failure(IllegalArgumentException("invalid speed: $kmh"))
        }
        return editSafely { it[SettingsKeys.SPEED] = kmh }
    }

    suspend fun setLoopRoute(loop: Boolean): Result<Unit> =
        editSafely { it[SettingsKeys.LOOP] = loop }

    suspend fun setGlowLevel(mode: GlowLevel): Result<Unit> =
        editSafely { it[SettingsKeys.GLOW_LEVEL] = mode.name }

    private suspend fun editSafely(block: (MutablePreferences) -> Unit): Result<Unit> = try {
        writePrefs(block)
        retryEpoch.update { it + 1L }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Log.w("SettingsStore", "failed to write settings", e)
        Result.failure(e)
    }
}

/**
 * Changes the lists as they are on disk, not as a screen last saw them: after a failed read a screen shows none, and
 * writing that back would erase the user's favourites. A list that did not change is left alone.
 */
private fun MutablePreferences.editPlaces(edit: SavedPlaces.() -> SavedPlaces) {
    val before = decodeSavedPlaces(this[SettingsKeys.FAVOURITE_PLACES], this[SettingsKeys.RECENT_PLACES]).first
    val after = before.edit()
    if (after.favourites != before.favourites) this[SettingsKeys.FAVOURITE_PLACES] = encodePlaces(after.favourites)
    if (after.recents != before.recents) this[SettingsKeys.RECENT_PLACES] = encodePlaces(after.recents)
}
