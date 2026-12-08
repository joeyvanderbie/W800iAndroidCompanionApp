package io.github.w800companion.notifications

import io.github.w800companion.protocol.Wire

/**
 * All WhatsApp and Signal chats (people and groups) that ever messaged us, so the W800i
 * can start a new message to any of them.
 *
 * - The chat list itself is stored (via [Storage]) and survives restarts.
 * - The *link* to a chat - the inline-reply action of its last notification -
 *   only lives in memory: Android cannot store it. A chat with a link is
 *   "live" and a message goes out directly; for the others the phone has to
 *   open the app (see ChatOpener).
 *
 * Generic in the action type so it can be unit tested without Android.
 */
class ChatDirectory<A>(private val storage: Storage, private val maxChats: Int = 50) {

    interface Storage {
        fun load(): String?
        fun save(data: String)
    }

    data class Chat(val id: Int, val app: String, val title: String, val lastAt: Long, val isGroup: Boolean)

    private val chats = HashMap<String, Chat>()
    private val actions = HashMap<String, A>()
    private var nextId = 1

    init {
        load()
    }

    /**
     * Remembers a chat and, when given, its current reply action.
     * @return true when what the handset shows changed (new chat, order, or live state)
     */
    @Synchronized
    fun remember(app: String, title: String, isGroup: Boolean, action: A?, at: Long): Boolean {
        if (title.isBlank()) return false
        val before = snapshot()
        val key = key(app, title)
        val old = chats[key]
        chats[key] = Chat(old?.id ?: nextId++, app, title, maxOf(at, old?.lastAt ?: 0), isGroup || old?.isGroup == true)
        if (action != null) actions[key] = action
        while (chats.size > maxChats) {
            val oldest = chats.values.minByOrNull { it.lastAt }!!
            chats.remove(key(oldest.app, oldest.title))
            actions.remove(key(oldest.app, oldest.title))
        }
        val changed = snapshot() != before
        if (changed || old == null || old.lastAt != chats[key]?.lastAt) save()
        return changed
    }

    /** Most recently active first. */
    @Synchronized
    fun list(): List<Chat> = chats.values.sortedByDescending { it.lastAt }

    @Synchronized
    fun byId(id: Int): Chat? = chats.values.firstOrNull { it.id == id }

    /** True when a message to this chat can be sent directly (its reply action is known). */
    @Synchronized
    fun isLive(chat: Chat): Boolean = actions.containsKey(key(chat.app, chat.title))

    @Synchronized
    fun action(chat: Chat): A? = actions[key(chat.app, chat.title)]

    /** The reply action stopped working (e.g. WhatsApp cancelled it). */
    @Synchronized
    fun forgetAction(chat: Chat) {
        actions.remove(key(chat.app, chat.title))
    }

    private fun snapshot() = list().map { it.id to actions.containsKey(key(it.app, it.title)) }

    private fun key(app: String, title: String) = "$app|$title"

    // --- persistence: one protocol-escaped line per chat --------------------

    private fun save() {
        val lines = mutableListOf(Wire.join("v1", nextId.toString()))
        chats.values.forEach { c ->
            lines += Wire.join(c.id.toString(), c.app, c.title, c.lastAt.toString(), if (c.isGroup) "g" else "")
        }
        storage.save(lines.joinToString("\n"))
    }

    private fun load() {
        val data = storage.load() ?: return
        val lines = data.split("\n")
        val header = Wire.split(lines.firstOrNull() ?: return)
        if (header[0] != "v1") return
        nextId = header.getOrNull(1)?.toIntOrNull() ?: 1
        lines.drop(1).forEach { line ->
            val f = Wire.split(line)
            val id = f.getOrNull(0)?.toIntOrNull() ?: return@forEach
            val app = f.getOrElse(1) { "" }
            val title = f.getOrElse(2) { "" }
            if (title.isEmpty()) return@forEach
            chats[key(app, title)] = Chat(id, app, title, f.getOrNull(3)?.toLongOrNull() ?: 0, f.getOrNull(4) == "g")
            if (id >= nextId) nextId = id + 1
        }
    }
}
