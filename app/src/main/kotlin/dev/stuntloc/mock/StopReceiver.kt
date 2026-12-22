package dev.stuntloc.mock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Target of the notification's "stop" action.
 *
 * A broadcast, not a service intent. The action used to be PendingIntent.getForegroundService(ACTION_STOP), and
 * every intent sent that way counts as a new foreground-service start: the system then demands startForeground()
 * within seconds, the service stopped instead, and the app was killed with ForegroundServiceDidNotStartInTimeException
 * four seconds after the user pressed stop (seen on the device 2026-12-02 21:24:04, unnoticed because the app was in
 * the background). stopService() carries no such obligation and is allowed from a receiver in any state.
 */
class StopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.stopService(Intent(context, MockService::class.java))
    }
}

/**
 * The user swiped the running notification away. It comes back, because it holds the stop key, but as an ordinary
 * notification: Android asks apps not to repost a Live Update the user dismissed.
 */
class NotificationDismissedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        MockService.liveUpdateDismissed = true
    }
}
