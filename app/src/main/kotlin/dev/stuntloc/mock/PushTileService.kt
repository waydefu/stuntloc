package dev.stuntloc.mock

import android.app.PendingIntent
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.StringRes
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import dev.stuntloc.MainActivity
import dev.stuntloc.R
import dev.stuntloc.ui.components.isStoppable
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Quick Settings tile: says whether a push is running, stops it, and otherwise opens the app.
 *
 * It never starts a push. A `location` foreground service has to start from a visible activity, and the gates in
 * front of it (permission, location services, developer options) are shown by the app.
 *
 * Not an active tile (no ACTIVE_TILE meta-data) on purpose: the system keeps the last look of an active tile until the
 * app updates it, and a killed process never does, so the tile would go on saying a push runs. This way it is bound
 * whenever the panel opens and reads [MockStateHolder], which a new process starts at [MockState.Idle].
 */
class PushTileService : TileService() {

    private val scope = MainScope()
    private var listening: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = scope.launch {
            // Running is published every second; the tile only changes with its look.
            MockStateHolder.state.map(::tileLook).distinctUntilChanged().collect(::show)
        }
    }

    override fun onStopListening() {
        listening?.cancel()
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        // The state now, not what the tile last showed. Stopping is allowed on a locked phone; the app is not.
        when {
            tileLook(MockStateHolder.state.value).stops -> sendBroadcast(Intent(this, StopReceiver::class.java))
            isLocked -> unlockAndRun(::openHome)
            else -> openHome()
        }
    }

    private fun show(look: TileLook) {
        val tile = qsTile ?: return
        val text = getString(look.subtitle)
        tile.state = if (look.stops) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = text
        tile.stateDescription = text // TalkBack
        tile.updateTile()
    }

    private fun openHome() = TileServiceCompat.startActivityAndCollapse(
        this,
        PendingIntentActivityWrapper(this, 0, MainActivity.homeIntent(this), PendingIntent.FLAG_UPDATE_CURRENT, false),
    )
}

/** @property stops a tap stops the push; the tile is lit exactly then. Any other tap opens the app. */
internal data class TileLook(val stops: Boolean, @param:StringRes val subtitle: Int)

internal fun tileLook(state: MockState): TileLook = TileLook(
    stops = state.isStoppable(),
    subtitle = when (state) {
        MockState.Idle -> R.string.flag_off
        MockState.Starting -> R.string.flag_starting
        MockState.Stopping -> R.string.flag_stopping
        is MockState.Running -> if (state.verified) R.string.tile_running else R.string.flag_unverified
        MockState.NeedLocationPermission -> R.string.strip_need_permission
        MockState.NeedLocationEnabled -> R.string.strip_need_location
        MockState.NeedDevOptionsSelection -> R.string.strip_need_dev_options
        is MockState.Failed -> if (state.needsCleanup) R.string.status_cleanup_unconfirmed else R.string.hud_failed
    },
)
