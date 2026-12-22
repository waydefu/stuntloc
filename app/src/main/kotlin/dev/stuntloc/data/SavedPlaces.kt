package dev.stuntloc.data

import dev.stuntloc.geo.LatLng

/** A point the picker offers again. An empty [name] means it has none and is shown by its coordinate. */
data class SavedPlace(val position: LatLng, val name: String = "") {
    /** What makes two points the same one: the 6 decimals the app shows. */
    internal val key: String = placeKey(position)

    val label: String get() = name.ifEmpty { position.format() }
}

/** The picker's favourites, in the order they were added, and the points last set as the target, newest first. */
data class SavedPlaces(
    val favourites: List<SavedPlace> = emptyList(),
    val recents: List<SavedPlace> = emptyList(),
) {
    val isEmpty: Boolean get() = favourites.isEmpty() && recents.isEmpty()
    val full: Boolean get() = favourites.size >= MAX_FAVOURITES

    fun favouriteAt(position: LatLng): SavedPlace? = placeKey(position).let { key -> favourites.firstOrNull { it.key == key } }

    /** The name [position] is already known by, or null. */
    fun nameAt(position: LatLng): String? {
        val key = placeKey(position)
        return (favourites + recents).firstOrNull { it.key == key }?.name?.ifEmpty { null }
    }

    /** [position] became the target. A favourite is on the row already, so it takes no place among the recents. */
    fun withRecent(position: LatLng, name: String): SavedPlaces {
        if (favouriteAt(position) != null) return this
        // Setting the point again from the map brings only a coordinate: keep the name its search gave it.
        val place = SavedPlace(position, cleanPlaceName(name, position).ifEmpty { nameAt(position).orEmpty() })
        return copy(recents = (listOf(place) + recents.filter { it.key != place.key }).take(MAX_RECENTS))
    }

    /** Adds a favourite, or renames the one at [position]. A new one is refused while the list is [full]. */
    fun withFavourite(position: LatLng, name: String): SavedPlaces {
        val place = SavedPlace(position, cleanPlaceName(name, position))
        return when {
            favouriteAt(position) != null -> copy(favourites = favourites.map { if (it.key == place.key) it.copy(name = place.name) else it })
            full -> this
            else -> copy(favourites = favourites + place, recents = recents.filter { it.key != place.key })
        }
    }

    fun withoutFavourite(position: LatLng): SavedPlaces =
        placeKey(position).let { key -> copy(favourites = favourites.filter { it.key != key }) }

    companion object {
        const val MAX_FAVOURITES = 20
        const val MAX_RECENTS = 5
        const val MAX_NAME_LENGTH = 40
    }
}

/** "-0.000000" and "0.000000" are the same place. */
private fun placeKey(position: LatLng): String = position.format().replace("-0.000000", "0.000000")

/** One line, no control characters, at most [SavedPlaces.MAX_NAME_LENGTH]; empty when it only repeats the coordinate. */
private fun cleanPlaceName(name: String, position: LatLng): String {
    val line = name.map { if (it.isISOControl() || it.isWhitespace()) ' ' else it }.joinToString("").trim()
    val short = line.take(SavedPlaces.MAX_NAME_LENGTH).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
    return short.trimEnd().takeUnless { it == position.format() }.orEmpty()
}

/** One place per line, `lat,lon,name`. The name is last and has no line break, so it may hold commas. */
internal fun encodePlaces(places: List<SavedPlace>): String =
    places.joinToString("\n") { "${it.position.lat},${it.position.lon},${it.name}" }

/**
 * Reads what [encodePlaces] wrote. A line that cannot be read is left out and the rest is kept; so are repeats and
 * whatever is over the limits. The second value tells whether anything was left out.
 */
internal fun decodeSavedPlaces(favourites: String?, recents: String?): Pair<SavedPlaces, Boolean> {
    val favouriteLines = favourites.placeLines()
    val recentLines = recents.placeLines()
    val saved = favouriteLines.mapNotNull(::decodePlace).distinctBy { it.key }.take(SavedPlaces.MAX_FAVOURITES)
    val savedKeys = saved.map { it.key }
    val last = recentLines.mapNotNull(::decodePlace).distinctBy { it.key }
        .filter { it.key !in savedKeys }.take(SavedPlaces.MAX_RECENTS)
    return SavedPlaces(saved, last) to (saved.size < favouriteLines.size || last.size < recentLines.size)
}

private fun String?.placeLines(): List<String> = if (isNullOrEmpty()) emptyList() else split('\n')

/** A line without its second comma was cut short, and its coordinate may be too, so it is not used. */
private fun decodePlace(line: String): SavedPlace? {
    val parts = line.split(',', limit = 3)
    if (parts.size != 3) return null
    val lat = parts[0].toDoubleOrNull() ?: return null
    val lon = parts[1].toDoubleOrNull() ?: return null
    val position = runCatching { LatLng(lat, lon) }.getOrNull() ?: return null
    return SavedPlace(position, cleanPlaceName(parts[2], position))
}
