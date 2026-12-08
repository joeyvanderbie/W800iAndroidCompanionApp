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
 * Fallback for a new WhatsApp or Signal message to a chat without a live reply link
 * (see [ChatDirectory]): the phone shows a notification "Send to <chat>";
 * tapping it opens WhatsApp with the text already typed, and the user only
 * presses Send.
 *
 * A notification is used because Android does not let a background app
 * open another app on screen, and the user has to unlock the phone anyway.
 * People are opened directly by their number (from the contacts): WhatsApp
 * with the text typed in, Signal where it supports that; otherwise, and for
 * groups, the app's share picker opens with the text.
 */
object ChatOpener {
    private const val TAG = "ChatOpener"
    private var nextNotificationId = 1000

    fun offer(context: Context, chat: ChatDirectory.Chat, text: String): String {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return context.getString(R.string.allow_notifications)
        }
        val pkg = when (chat.app) {
            "WAB" -> NotificationExtractor.WHATSAPP_BUSINESS
            "SIG" -> NotificationExtractor.SIGNAL
            else -> NotificationExtractor.WHATSAPP
        }
        val number = if (chat.isGroup) null else ContactFinder.whatsAppNumber(context, chat.title)
        val direct = when {
            number == null -> null
            chat.app == "SIG" -> signalChatIntent(context, number, text)
            else -> chatIntent(context, pkg, number, text)
        }
        val intent = direct ?: shareIntent(pkg, text)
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

    /**
     * Signal cannot open a chat with text typed in through a link; it does
     * handle "smsto:" for a number (with the text) on many versions. When it
     * does not, the caller falls back to Signal's share picker.
     */
    private fun signalChatIntent(context: Context, number: String, text: String): Intent? {
        val intent = Intent(Intent.ACTION_SENDTO, "smsto:+$number".toUri())
            .setPackage(NotificationExtractor.SIGNAL)
            .putExtra("sms_body", text)
            .putExtra(Intent.EXTRA_TEXT, text)
        return intent.takeIf { it.resolveActivity(context.packageManager) != null }
    }

    /** The app's share picker with [text] (choose the chat), for groups and unknown numbers. */
    private fun shareIntent(pkg: String, text: String): Intent =
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage(pkg)
}
