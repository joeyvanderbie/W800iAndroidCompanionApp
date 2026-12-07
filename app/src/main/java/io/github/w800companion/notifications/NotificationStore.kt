package io.github.w800companion.notifications

import android.app.Notification

/** What we forward for one Android notification (already simplified for the handset). */
data class ForwardedNotification(
    val key: String,
    val app: String,
    val title: String,
    val text: String,
    val time: String,
    /** Date and time for the chat header, e.g. "07-Dec-26 08:42". */
    val date: String = "",
    /** WhatsApp/SMS group conversation. */
    val isGroup: Boolean = false,
    /** When the newest message in this notification was sent (ms since epoch). */
    val newestMessageAt: Long = 0,
    /** True when the newest message is our own (e.g. right after replying): no buzz. */
    val lastFromMe: Boolean = false,
    /** Unread messages in this chat, shown on the handset as "Anna (2)". */
    val count: Int = 1,
    /** Messages with sender for the W800i's chat view (NOTIF `chat` field). */
    val chat: String = "",
    val replyAction: Notification.Action? = null,
    val readAction: Notification.Action? = null,
    /** Synthetic test entry: replies are handled by this app itself. */
    val localReply: Boolean = false,
)

/**
 * Notifications currently known to the handset, with the short numeric ids
 * used on the wire. Thread-safe: called from the listener (main thread) and
 * the Bluetooth threads.
 */
class NotificationStore(private val maxEntries: Int = 30) {

    data class Entry(val id: Int, val n: ForwardedNotification) {
        val canReply get() = n.replyAction != null || n.localReply
        // Own entries (missed calls, test messages) can always be "read": that removes them.
        val canMarkRead get() = n.readAction != null || isSynthetic(n.key)

        fun flags(alert: Boolean) = buildString {
            if (canReply) append('R')
            if (canMarkRead) append('M')
            if (alert) append('N')
        }
    }

    /** Result of [upsert]: the entry, whether its visible content changed, and evicted entries. */
    data class Upsert(val entry: Entry, val changed: Boolean, val evicted: List<Entry>)

    private val byKey = LinkedHashMap<String, Entry>()
    private var nextId = 1

    @Synchronized
    fun upsert(n: ForwardedNotification): Upsert {
        val old = byKey.remove(n.key)
        val entry = Entry(old?.id ?: allocateId(), n)
        byKey[n.key] = entry // re-insert: most recent last
        val changed = old == null || old.n.title != n.title || old.n.text != n.text || old.n.count != n.count
        val evicted = mutableListOf<Entry>()
        while (byKey.size > maxEntries) {
            val oldestKey = byKey.keys.first()
            evicted += byKey.remove(oldestKey)!!
        }
        return Upsert(entry, changed, evicted)
    }

    @Synchronized
    fun remove(key: String): Entry? = byKey.remove(key)

    @Synchronized
    fun byId(id: Int): Entry? = byKey.values.firstOrNull { it.id == id }

    /** Oldest first. */
    @Synchronized
    fun snapshot(): List<Entry> = byKey.values.toList()

    /** Removes entries whose key is not in [keep] and not synthetic; returns them. */
    @Synchronized
    fun retainOnly(keep: Set<String>): List<Entry> {
        val gone = byKey.values.filter { it.n.key !in keep && !isSynthetic(it.n.key) }
        gone.forEach { byKey.remove(it.n.key) }
        return gone
    }

    private fun allocateId(): Int {
        val used = byKey.values.map { it.id }.toSet()
        while (nextId in used) nextId = next(nextId)
        val id = nextId
        nextId = next(nextId)
        return id
    }

    private fun next(id: Int) = if (id >= 9999) 1 else id + 1

    companion object {
        /** Keys of entries created by this app (missed calls, test messages). */
        const val SYNTHETIC_PREFIX = "w800:"

        fun isSynthetic(key: String) = key.startsWith(SYNTHETIC_PREFIX)
    }
}
