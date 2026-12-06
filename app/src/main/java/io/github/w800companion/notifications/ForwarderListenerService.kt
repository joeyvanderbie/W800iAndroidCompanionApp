package io.github.w800companion.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.w800companion.Hub

/**
 * Receives every notification on the phone (once the user has granted
 * notification access) and hands them to [Hub], which filters and forwards
 * WhatsApp / SMS notifications to the W800i.
 */
class ForwarderListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        Hub.listener = this
        Hub.onListenerConnected(activeNotifications.orEmpty())
    }

    override fun onListenerDisconnected() {
        if (Hub.listener === this) Hub.listener = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Hub.onNotificationPosted(sbn, alert = true)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        Hub.onNotificationRemoved(sbn.key)
    }
}
