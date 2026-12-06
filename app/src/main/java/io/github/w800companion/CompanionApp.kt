package io.github.w800companion

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class CompanionApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Hub.init(this)
        val channel = NotificationChannel(
            CHANNEL_LINK,
            getString(R.string.channel_link),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.channel_link_description)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_LINK = "link"
    }
}
