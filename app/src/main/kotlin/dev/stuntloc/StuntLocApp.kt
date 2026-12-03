package dev.stuntloc

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.util.Log
import dev.stuntloc.mock.CleanupResult
import dev.stuntloc.mock.MockEngine

class StuntLocApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createPushChannel()
        // Do not assume the OS removed test providers after a force-stop, crash or reinstall.
        // Without OP_MOCK_LOCATION, removeTestProvider throws SecurityException and cleanup cannot be verified.
        when (val cleanup = MockEngine(this).removeLeftovers()) {
            CleanupResult.Cleaned -> Unit
            is CleanupResult.Failed -> {
                val details = cleanup.failures.entries.joinToString { (provider, error) ->
                    "$provider: ${error.javaClass.simpleName}"
                }
                Log.w(TAG, "Leftover mock provider cleanup unverified on startup ($details)")
            }
        }
    }

    /**
     * The foreground service notification is mandatory while pushing, and it is also the only place the current
     * coordinate is visible once the app is in the background — so it is set LOW rather than MIN: it must stay
     * readable in the shade, but must never make a sound.
     */
    private fun createPushChannel() {
        val channel = NotificationChannel(
            PUSH_CHANNEL_ID,
            getString(R.string.app_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "StuntLocApp"
        const val PUSH_CHANNEL_ID = "push"
    }
}
