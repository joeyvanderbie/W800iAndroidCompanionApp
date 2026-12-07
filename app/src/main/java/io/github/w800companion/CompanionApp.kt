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
        val send = NotificationChannel(
            CHANNEL_SEND,
            "Messages to finish",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "WhatsApp messages typed on the W800i that need a tap on the phone"
        }
        getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(channel, send))
    }

    companion object {
        const val CHANNEL_LINK = "link"
        const val CHANNEL_SEND = "send"
    }
}
