package io.github.w800companion.notifications

import android.app.Notification
import android.content.Context
import android.provider.Telephony
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import io.github.w800companion.Prefs
import io.github.w800companion.protocol.HandsetText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Decides which notifications are forwarded and turns them into [ForwardedNotification]s. */
object NotificationExtractor {

    const val WHATSAPP = "com.whatsapp"
    const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"

    /** Common SMS apps, in addition to whatever the default SMS app is. */
    private val KNOWN_SMS_APPS = setOf(
        "com.google.android.apps.messaging",
        "com.android.messaging",
        "com.samsung.android.messaging",
    )

    private const val MAX_MESSAGES = 5

    private val skippedCategories = setOf(
        Notification.CATEGORY_PROGRESS,
        Notification.CATEGORY_SERVICE,
        Notification.CATEGORY_SYSTEM,
        Notification.CATEGORY_STATUS,
        Notification.CATEGORY_TRANSPORT,
    )

    /** Short tag for the handset, or null if notifications of [pkg] are not forwarded. */
    fun appTag(pkg: String, prefs: Prefs, defaultSmsPackage: String?): String? = when {
        pkg == WHATSAPP -> "WA".takeIf { prefs.forwardWhatsApp }
        pkg == WHATSAPP_BUSINESS -> "WAB".takeIf { prefs.forwardWhatsApp }
        pkg == defaultSmsPackage || pkg in KNOWN_SMS_APPS -> "SMS".takeIf { prefs.forwardSms }
        else -> null
    }

    fun extract(context: Context, sbn: StatusBarNotification, prefs: Prefs): ForwardedNotification? {
        val tag = appTag(sbn.packageName, prefs, Telephony.Sms.getDefaultSmsPackage(context)) ?: return null
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        val isCall = n.category == Notification.CATEGORY_CALL
        if (!isCall && n.flags and Notification.FLAG_ONGOING_EVENT != 0) return null
        if (n.category in skippedCategories) return null

        val extras = n.extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val rawTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: style?.conversationTitle
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)
        val title = HandsetText.title(rawTitle)

        var lastFromMe = false
        var unread = n.number.takeIf { it > 0 } ?: 1
        var chat = ""
        val rawText: CharSequence? = if (!isCall && style != null && style.messages.isNotEmpty()) {
            val me = style.user.name?.toString()
            val all = style.messages.map { m ->
                val sender = m.person?.name?.toString()
                ChatLine(sender = sender, text = m.text?.toString().orEmpty(), fromMe = m.person == null || sender == me)
            }
            lastFromMe = all.last().fromMe
            unread = unreadCount(all)
            chat = chatField(all.takeLast(MAX_MESSAGES), title, meLabel = me ?: "Me")
            formatChat(all.takeLast(MAX_MESSAGES), title, style.isGroupConversation, meLabel = me ?: "Me")
        } else {
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)
        }
        val text = HandsetText.text(rawText)
        if (title.isEmpty() && text.isEmpty()) return null

        val actions = n.actions.orEmpty()
        val reply = if (isCall) null else findReplyAction(actions)
        val read = if (isCall) null else findReadAction(actions)

        return ForwardedNotification(
            key = sbn.key,
            app = tag,
            title = title,
            text = text,
            time = formatTime(sbn.postTime),
            lastFromMe = lastFromMe,
            count = unread,
            chat = chat,
            replyAction = reply,
            readAction = read,
        )
    }

    data class ChatLine(val sender: String?, val text: String, val fromMe: Boolean)

    private const val MAX_CHAT_MESSAGE = 200
    private const val MAX_CHAT_TOTAL = 900

    /**
     * The NOTIF `chat` field (docs/PROTOCOL.md): one message per line,
     * `who TAB sender TAB text`, who = `m` for our own messages, `o` for
     * others. Lets the W800i draw the chat with left/right bubbles.
     * Kept to [MAX_CHAT_TOTAL] characters, dropping the oldest messages.
     */
    fun chatField(lines: List<ChatLine>, title: String, meLabel: String): String {
        val encoded = lines.map { line ->
            val who = if (line.fromMe) "m" else "o"
            val sender = HandsetText.title(if (line.fromMe) meLabel else line.sender ?: title)
            val text = HandsetText.simplify(line.text).replace('\n', ' ').replace('\t', ' ').let {
                if (it.length > MAX_CHAT_MESSAGE) it.take(MAX_CHAT_MESSAGE - 1) + "~" else it
            }
            "$who\t${sender.replace('\t', ' ')}\t$text"
        }.toMutableList()
        while (encoded.size > 1 && encoded.sumOf { it.length + 1 } > MAX_CHAT_TOTAL) {
            encoded.removeAt(0)
        }
        return encoded.joinToString("\n")
    }

    /**
     * Unread messages in a chat: the messages after our own last message.
     * 0 when the newest message is our own (e.g. right after replying).
     */
    fun unreadCount(lines: List<ChatLine>): Int = lines.takeLastWhile { !it.fromMe }.size

    /**
     * Formats the last messages of a chat, one per line. In a one-to-one chat
     * the other person's name is already the title, so only our own messages
     * get a prefix; in groups every line is prefixed with the sender.
     */
    fun formatChat(lines: List<ChatLine>, title: String, isGroup: Boolean, meLabel: String): String =
        lines.joinToString("\n") { line ->
            val sender = if (line.fromMe) meLabel else line.sender
            when {
                sender.isNullOrEmpty() -> line.text
                !isGroup && !line.fromMe && (sender == title || title.isEmpty()) -> line.text
                else -> "$sender: ${line.text}"
            }
        }

    private fun findReplyAction(actions: Array<out Notification.Action>): Notification.Action? {
        val withInput = actions.filter { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        return withInput.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY }
            ?: withInput.firstOrNull()
    }

    private val readWords = listOf("read", "gelezen", "gelesen", "lu", "leído", "letto")

    private fun findReadAction(actions: Array<out Notification.Action>): Notification.Action? =
        actions.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ }
            ?: actions.firstOrNull { a ->
                a.remoteInputs.isNullOrEmpty() &&
                    a.title?.toString()?.lowercase()?.let { t -> readWords.any { t.contains(it) } } == true
            }

    private fun formatTime(millis: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
}
