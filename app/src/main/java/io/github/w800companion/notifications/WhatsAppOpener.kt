package io.github.w800companion.notifications

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import io.github.w800companion.CompanionApp
import io.github.w800companion.R
import io.github.w800companion.contacts.ContactFinder

/**
 * Fallback for a new WhatsApp message to a chat without a live reply link
 * (see [ChatDirectory]): the phone shows a notification "Send to <chat>";
 * tapping it opens WhatsApp with the text already typed, and the user only
 * presses Send.
 *
 * A notification is used because Android does not let a background app
 * open another app on screen, and the user has to unlock the phone anyway.
 * People are opened directly by their WhatsApp number (from the contacts);
 * for groups WhatsApp opens its chat picker with the text.
 */
object WhatsAppOpener {
    private const val TAG = "WhatsAppOpener"
    private var nextNotificationId = 1000

    fun offer(context: Context, chat: ChatDirectory.Chat, text: String): String {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return context.getString(R.string.allow_notifications)
        }
        val pkg = if (chat.app == "WAB") NotificationExtractor.WHATSAPP_BUSINESS else NotificationExtractor.WHATSAPP
        val number = if (chat.isGroup) null else ContactFinder.whatsAppNumber(context, chat.title)
        val intent = (if (number != null) chatIntent(context, pkg, number, text) else null)
            ?: shareIntent(pkg, text)
        val id = synchronized(this) { nextNotificationId++ }
        val tap = PendingIntent.getActivity(
            context, id, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val how = if (number != null) {
            context.getString(R.string.how_tap_send)
        } else {
            context.getString(R.string.how_tap_choose, chat.title)
        }
        val notification = Notification.Builder(context, CompanionApp.CHANNEL_SEND)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(context.getString(R.string.send_to_title, chat.title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText("$text\n\n$how"))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .build()
        return try {
            context.getSystemService(android.app.NotificationManager::class.java).notify(id, notification)
            context.getString(if (number != null) R.string.tap_then_send else R.string.tap_choose_chat)
        } catch (e: Exception) {
            Log.w(TAG, "Could not post notification", e)
            context.getString(R.string.could_not_open_whatsapp)
        }
    }

    /** Opens the chat with [number] (digits, with country code) and [text] typed in. */
    private fun chatIntent(context: Context, pkg: String, number: String, text: String): Intent? {
        val candidates = listOf(
            Intent(Intent.ACTION_VIEW, "whatsapp://send?phone=$number&text=${Uri.encode(text)}".toUri()).setPackage(pkg),
            Intent(Intent.ACTION_VIEW, "https://wa.me/$number?text=${Uri.encode(text)}".toUri()).setPackage(pkg),
            Intent(Intent.ACTION_VIEW, "https://wa.me/$number?text=${Uri.encode(text)}".toUri()),
        )
        return candidates.firstOrNull { it.resolveActivity(context.packageManager) != null }
    }

    /** WhatsApp's chat picker with [text], for groups and unknown numbers. */
    private fun shareIntent(pkg: String, text: String): Intent =
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage(pkg)
}
