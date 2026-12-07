package io.github.w800companion.notifications

/**
 * Chats that a *new* message can be sent to from the W800i.
 *
 * WhatsApp has no API for sending messages, but each chat notification
 * carries an inline-reply action. The newest reply action of every chat
 * that messaged us is remembered here (also after its notification is
 * gone), so the handset can start a message to it later.
 *
 * Generic in the action type so it can be unit tested without Android.
 */
class RecentChats<A>(private val maxChats: Int = 20) {

    data class Chat<A>(val id: Int, val app: String, val title: String, val action: A, val lastAt: Long)

    private val byKey = HashMap<String, Chat<A>>()
    private var nextId = 1

    /**
     * Remembers (or refreshes) a chat.
     * @return true when the list shown on the handset changed (new chat or new order)
     */
    @Synchronized
    fun remember(app: String, title: String, action: A, at: Long): Boolean {
        if (title.isBlank()) return false
        val before = list().map { it.id }
        val key = "$app|$title"
        val old = byKey[key]
        byKey[key] = Chat(old?.id ?: nextId++, app, title, action, maxOf(at, old?.lastAt ?: 0))
        while (byKey.size > maxChats) {
            byKey.remove(byKey.entries.minByOrNull { it.value.lastAt }!!.key)
        }
        return list().map { it.id } != before
    }

    /** Most recently active first. */
    @Synchronized
    fun list(): List<Chat<A>> = byKey.values.sortedByDescending { it.lastAt }

    @Synchronized
    fun byId(id: Int): Chat<A>? = byKey.values.firstOrNull { it.id == id }
}
