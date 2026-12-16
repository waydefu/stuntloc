package dev.stuntloc

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import dev.stuntloc.data.MapStyleLoader
import dev.stuntloc.mock.MockService
import java.io.File

class StuntLocApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createPushChannel()
        MapStyleLoader.attachDiskCache(File(cacheDir, "map-style"))
        // Do not assume the OS removed test providers after a force-stop, crash or reinstall.
        MockService.recoverLeftovers(this)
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
        const val PUSH_CHANNEL_ID = "push"
    }
}
