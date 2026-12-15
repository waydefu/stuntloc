package dev.stuntloc.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.stuntloc.data.Place

/**
 * Which search the picker's result list answers (issue #40). A list is shown, and selectable, only while it belongs
 * to the latest search and to the text still in the box: starting a search, cancelling it, or editing the text away
 * from what was searched drops it, and an answer from a search that has since been superseded is ignored. Picking a
 * result writes the target at once, so a stale row must never be pickable.
 *
 * Main thread only, like the screen that owns it.
 */
internal class SearchResults {
    var places: List<Place> by mutableStateOf(emptyList())
        private set
    private var forQuery: String? = null
    private var ticket = 0L

    /** A search for [query] starts: whatever was shown goes. Returns the ticket its answer must carry. */
    fun begin(query: String): Long {
        drop()
        forQuery = query.trim()
        return ticket
    }

    /** The answer of the search holding [ticket]; false, and nothing shown, if that search is no longer the latest. */
    fun deliver(ticket: Long, found: List<Place>): Boolean {
        if (ticket != this.ticket) return false
        places = found
        return true
    }

    /**
     * The box now reads [text]. If that is no longer what was searched, the search and its results are dropped and
     * this returns true, so the caller can stop the search and clear what it said about it.
     */
    fun edited(text: String): Boolean {
        val searched = forQuery ?: return false
        if (text.trim() == searched) return false
        drop()
        return true
    }

    /** Cancelled, edited away or picked: nothing shown, and no earlier search can deliver any more. */
    fun drop() {
        ticket++
        places = emptyList()
        forQuery = null
    }

    /** [place] if it is a row of the list on screen now (the list is then dropped), else null. */
    fun take(place: Place): Place? {
        if (places.none { it === place }) return null
        drop()
        return place
    }
}
