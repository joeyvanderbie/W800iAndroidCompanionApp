package io.github.w800companion

import android.annotation.SuppressLint
import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import androidx.core.content.edit
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import android.util.Log
import io.github.w800companion.calls.CallController
import io.github.w800companion.link.BluetoothLink
import io.github.w800companion.contacts.ContactFinder
import io.github.w800companion.notifications.AlertPolicy
import io.github.w800companion.notifications.ChatDirectory
import io.github.w800companion.notifications.ChatOpener
import io.github.w800companion.protocol.ChatRow
import io.github.w800companion.sms.SmsSender
import io.github.w800companion.notifications.ForwardedNotification
import io.github.w800companion.notifications.ForwarderListenerService
import io.github.w800companion.notifications.NotificationExtractor
import io.github.w800companion.notifications.NotificationStore
import io.github.w800companion.protocol.CallState
import io.github.w800companion.protocol.HandsetCommand
import io.github.w800companion.protocol.HandsetText
import io.github.w800companion.protocol.Messages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Process-wide glue between the three moving parts, which Android creates
 * independently of each other:
 *
 * - [ForwarderListenerService] (bound by the system once notification access is granted)
 * - [io.github.w800companion.link.CompanionService] which owns the [BluetoothLink] and [CallController]
 * - the UI, which observes [linkState] and [lastEvent]
 */
object Hub {
    private const val TAG = "Hub"

    lateinit var appContext: Context
        private set
    lateinit var prefs: Prefs
        private set

    val store = NotificationStore()

    private val _linkState = MutableStateFlow<LinkState>(LinkState.Stopped)
    val linkState: StateFlow<LinkState> = _linkState.asStateFlow()

    /** Last noteworthy event, shown in the UI (e.g. "Reply sent to Anna"). */
    private val _lastEvent = MutableStateFlow("")
    val lastEvent: StateFlow<String> = _lastEvent.asStateFlow()

    // These hold the running services' contexts on purpose: they are set by
    // the services when they start and cleared again in onDestroy /
    // onListenerDisconnected, so they never outlive their service.
    @SuppressLint("StaticFieldLeak")
    @Volatile var link: BluetoothLink? = null
    @SuppressLint("StaticFieldLeak")
    @Volatile var calls: CallController? = null
    @SuppressLint("StaticFieldLeak")
    @Volatile var listener: ForwarderListenerService? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = Prefs(appContext)
    }

    /** True while CompanionService runs; set by the service itself. */
    @Volatile var serviceRunning = false

    fun setLinkState(state: LinkState) {
        // After the service stopped, a late update from the Bluetooth thread
        // must not make the UI believe it is still running.
        if (!serviceRunning && state != LinkState.Stopped) return
        _linkState.value = state
    }

    /** Records an event for the status card (and logcat). */
    fun event(text: String) {
        Log.i(TAG, text)
        _lastEvent.value = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()) + "  " + text
    }

    private fun s(id: Int, vararg args: Any): String = appContext.getString(id, *args)

    private fun send(line: String) {
        link?.send(line)
    }

    // ------------------------------------------------------------------
    // Notifications (from the listener)
    // ------------------------------------------------------------------

    fun onListenerConnected(active: Array<out StatusBarNotification>) {
        // Forget notifications that disappeared while we were not listening.
        store.retainOnly(active.map { it.key }.toSet()).forEach { send(Messages.remove(it.id)) }
        active.forEach { onNotificationPosted(it, alert = false) }
    }

    fun onNotificationPosted(sbn: StatusBarNotification, alert: Boolean) {
        val n = sbn.notification
        // The dialer's incoming-call notification often knows the caller's
        // name even when it is not in the contacts.
        if (n.category == Notification.CATEGORY_CALL && sbn.packageName !in NotificationExtractor.MESSENGERS) {
            n.extras.getCharSequence(Notification.EXTRA_TITLE)?.let { calls?.offerCallerName(it.toString()) }
        }
        val forwarded = try {
            NotificationExtractor.extract(appContext, sbn, prefs)
        } catch (e: Exception) {
            Log.w(TAG, "Could not read notification from ${sbn.packageName}", e)
            null
        } ?: return
        forward(forwarded, alert)
    }

    fun onNotificationRemoved(key: String) {
        store.remove(key)?.let { send(Messages.remove(it.id)) }
    }

    /** WhatsApp and Signal chats a new message can be sent to, stored across restarts (see [ChatDirectory]). */
    private val chatDirectory by lazy {
        val sp = appContext.getSharedPreferences("chats", Context.MODE_PRIVATE)
        ChatDirectory<Notification.Action>(object : ChatDirectory.Storage {
            override fun load(): String? = sp.getString("directory", null)
            override fun save(data: String) = sp.edit { putString("directory", data) }
        })
    }

    private fun rememberChat(n: ForwardedNotification) {
        if (n.app !in NotificationExtractor.CHAT_APPS) return
        if (n.replyAction == null && n.text.isEmpty()) return
        if (chatDirectory.remember(n.app, n.title, n.isGroup, n.replyAction, n.newestMessageAt)) send(chatsMessage())
    }

    private fun chatsMessage() = Messages.chats(
        chatDirectory.list().map { ChatRow(it.id, it.app, it.title, chatDirectory.isLive(it)) },
    )

    private fun forward(n: ForwardedNotification, alert: Boolean) {
        rememberChat(n)
        val result = store.upsert(n)
        result.evicted.forEach { send(Messages.remove(it.id)) }
        if (!result.changed) return // re-posted without visible change: nothing to send
        val buzz = alert && !n.lastFromMe && alertPolicy.shouldAlert(n.key, n.newestMessageAt, System.currentTimeMillis())
        if (buzz) event(s(R.string.ev_alerted, n.title))
        send(notifMessage(result.entry, buzz))
    }

    /** Decides when the W800i may buzz and pop up; see [AlertPolicy]. */
    private val alertPolicy = AlertPolicy()

    private fun notifMessage(e: NotificationStore.Entry, alert: Boolean) =
        Messages.notif(e.id, e.n.app, e.n.title, e.n.text, e.flags(alert), e.n.time, e.n.count, e.n.chat, e.n.date)

    // ------------------------------------------------------------------
    // Calls (from CallController)
    // ------------------------------------------------------------------

    fun onCallChanged(info: CallController.CallInfo) {
        if (!prefs.forwardCalls) return
        send(Messages.call(info.state, info.number, info.name))
    }

    fun onMissedCall(info: CallController.CallInfo) {
        if (!prefs.forwardCalls) return
        val who = info.name.ifEmpty { info.number.ifEmpty { s(R.string.unknown_number) } }
        val detail = if (info.name.isNotEmpty() && info.number.isNotEmpty()) "$who\n${info.number}" else who
        addSynthetic(app = "CALL", title = s(R.string.missed_call), text = detail)
        event(s(R.string.ev_missed_call, who))
    }

    /** Sends a test message to the handset; replying to it is answered locally. */
    fun sendTestNotification() {
        addSynthetic(app = "TEST", title = s(R.string.test_title), text = s(R.string.test_text), replyable = true)
        event(s(if (link?.isConnected == true) R.string.ev_test_sent else R.string.ev_test_queued))
    }

    private fun addSynthetic(app: String, title: String, text: String, replyable: Boolean = false) {
        val key = NotificationStore.SYNTHETIC_PREFIX + app + ":" + System.currentTimeMillis()
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        forward(
            ForwardedNotification(
                key = key,
                app = app,
                title = HandsetText.title(title),
                text = HandsetText.text(text),
                time = time,
                date = NotificationExtractor.formatDate(System.currentTimeMillis()),
                newestMessageAt = System.currentTimeMillis(),
                localReply = replyable,
            ),
            alert = true,
        )
    }

    // ------------------------------------------------------------------
    // Handset connection + commands (from CompanionService / BluetoothLink)
    // ------------------------------------------------------------------

    /** Full state transfer after the W800i (re)connects. */
    fun sendFullSync() {
        send(Messages.hello(Build.MODEL))
        send(Messages.clear())
        store.snapshot().forEach { send(notifMessage(it, alert = false)) }
        val call = calls?.current
        if (call != null && prefs.forwardCalls) send(Messages.call(call.state, call.number, call.name))
        // Sent ahead, so the W800i's "New message" screens open without waiting.
        send(Messages.favourites(ContactFinder.favourites(appContext)))
        send(chatsMessage())
    }

    fun handle(cmd: HandsetCommand) {
        when (cmd) {
            is HandsetCommand.Hello -> {
                val state = _linkState.value
                if (state is LinkState.Connected) _linkState.value = state.copy(handset = cmd.handsetName)
                event(s(R.string.ev_hello, cmd.handsetName))
            }
            is HandsetCommand.Ping -> send(Messages.pong(cmd.token))
            HandsetCommand.Pong -> Unit
            HandsetCommand.Sync -> sendFullSync()
            HandsetCommand.Answer -> callCommand(s(R.string.cmd_answer)) { it.answer() }
            HandsetCommand.Reject -> callCommand(s(R.string.cmd_reject)) { it.reject() }
            HandsetCommand.Silence -> callCommand(s(R.string.cmd_silence)) { it.silence() }
            is HandsetCommand.Reply -> status(reply(cmd.id, cmd.text))
            is HandsetCommand.Read -> status(markRead(cmd.id))
            is HandsetCommand.Dismiss -> status(dismiss(cmd.id))
            is HandsetCommand.Find -> send(Messages.found(cmd.token, ContactFinder.search(appContext, cmd.query)))
            is HandsetCommand.SendChat -> status(sendToChat(cmd.chatId, cmd.text))
            is HandsetCommand.SendSms -> {
                val result = SmsSender.send(appContext, cmd.number, cmd.text)
                event(s(R.string.ev_sms, cmd.number, result))
                status(result)
            }
            is HandsetCommand.Unknown -> Log.d(TAG, "Ignoring unknown message: ${cmd.line}")
        }
    }

    private fun status(message: String?) {
        if (message != null) send(Messages.status(message))
    }

    private inline fun callCommand(name: String, action: (CallController) -> String) {
        val c = calls
        val result = c?.let(action) ?: s(R.string.calls_not_available)
        event(s(R.string.ev_call_command, name, result))
        status(result)
    }

    private fun reply(id: Int, text: String): String {
        val entry = store.byId(id) ?: return s(R.string.message_gone)
        if (entry.n.localReply) {
            event(s(R.string.ev_test_reply, text))
            return s(R.string.test_reply_received)
        }
        val action = entry.n.replyAction ?: return s(R.string.cannot_reply)
        if (!sendViaAction(action, text)) return s(R.string.reply_failed)
        event(s(R.string.ev_reply_sent, entry.n.title))
        markReadAfterReply(entry)
        return s(R.string.reply_sent)
    }

    /**
     * New message to a stored chat: directly through its reply action when the
     * link is live, otherwise the phone offers to open WhatsApp (tap + Send).
     */
    private fun sendToChat(chatId: Int, text: String): String {
        val chat = chatDirectory.byId(chatId) ?: return s(R.string.chat_gone)
        val action = chatDirectory.action(chat)
        if (action != null) {
            if (sendViaAction(action, text)) {
                event(s(R.string.ev_new_message, chat.title))
                return s(R.string.message_sent)
            }
            chatDirectory.forgetAction(chat) // the link stopped working
            send(chatsMessage())
        }
        event(s(R.string.ev_waiting_tap, chat.title))
        return ChatOpener.offer(appContext, chat, text)
    }

    /** Fills in the inline-reply [RemoteInput] of [action] with [text] and fires it. */
    private fun sendViaAction(action: Notification.Action, text: String): Boolean {
        val inputs = action.remoteInputs ?: return false
        return try {
            val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
            RemoteInput.addResultsToIntent(inputs, intent, results)
            RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
            action.actionIntent.send(appContext, 0, intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Sending through notification action failed", e)
            false
        }
    }

    /**
     * Replying means the chat has been read: trigger its "mark as read"
     * action too. Delayed a little so the messaging app handles the reply first.
     */
    private fun markReadAfterReply(entry: NotificationStore.Entry) {
        val read = entry.n.readAction ?: return
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                read.actionIntent.send()
            } catch (e: Exception) {
                Log.w(TAG, "Mark as read after reply failed", e)
            }
        }, 700)
    }

    private fun markRead(id: Int): String {
        val entry = store.byId(id) ?: return s(R.string.message_gone)
        if (NotificationStore.isSynthetic(entry.n.key)) return removeSynthetic(entry)
        val action = entry.n.readAction ?: return s(R.string.cannot_mark_read)
        return try {
            action.actionIntent.send()
            s(R.string.marked_read)
        } catch (e: Exception) {
            Log.w(TAG, s(R.string.mark_read_failed), e)
            s(R.string.mark_read_failed)
        }
    }

    private fun dismiss(id: Int): String? {
        val entry = store.byId(id) ?: return s(R.string.message_gone)
        if (NotificationStore.isSynthetic(entry.n.key)) {
            removeSynthetic(entry)
            return null
        }
        val l = listener ?: return s(R.string.access_off)
        l.cancelNotification(entry.n.key) // onNotificationRemoved sends REMOVE
        return null
    }

    private fun removeSynthetic(entry: NotificationStore.Entry): String {
        store.remove(entry.n.key)
        send(Messages.remove(entry.id))
        return s(R.string.removed)
    }
}
