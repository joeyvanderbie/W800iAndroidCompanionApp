package io.github.w800companion.protocol

/** Builders for phone → handset messages. */
object Messages {
    fun hello(phoneName: String) = Wire.join("HELLO", Wire.PROTOCOL_VERSION, phoneName)
    fun ping(token: String) = Wire.join("PING", token)
    fun pong(token: String) = Wire.join("PONG", token)
    fun clear() = Wire.join("CLEAR")
    fun remove(id: Int) = Wire.join("REMOVE", id.toString())
    fun status(message: String) = Wire.join("STATUS", HandsetText.simplify(message))

    fun notif(
        id: Int,
        app: String,
        title: String,
        text: String,
        flags: String,
        time: String,
        count: Int,
        chat: String = "",
        date: String = "",
    ) = Wire.join("NOTIF", id.toString(), app, title, text, flags, time, count.toString(), chat, date)

    fun call(state: CallState, number: String, name: String) =
        Wire.join("CALL", state.name, number, HandsetText.simplify(name))

    /** Favourite contacts for new SMS messages: rows of name, label, number. */
    fun favourites(rows: List<ContactRow>) = Wire.join("FAVS", table(rows.map { listOf(it.name, it.label, it.number) }))

    /** Answer to a handset FIND: rows of name, label, number. */
    fun found(token: String, rows: List<ContactRow>) =
        Wire.join("FOUND", token, table(rows.map { listOf(it.name, it.label, it.number) }))

    /**
     * WhatsApp chats a new message can be sent to: rows of id, app, title,
     * link ("L" = direct, "P" = finish on the phone).
     */
    fun chats(rows: List<ChatRow>) =
        Wire.join("CHATS", table(rows.map { listOf(it.id.toString(), it.app, it.title, if (it.live) "L" else "P") }))

    /**
     * A small table inside one field: rows separated by LF, columns by TAB
     * (both removed from the values), values simplified for the W800i font.
     */
    fun table(rows: List<List<String>>): String = rows.joinToString("\n") { row ->
        row.joinToString("\t") { HandsetText.simplify(it).replace('\n', ' ').replace('\t', ' ') }
    }
}

/** A contact phone number offered for a new SMS. */
data class ContactRow(val name: String, val label: String, val number: String)

/** A chat a new WhatsApp message can be sent to; [live] = directly, else finished on the phone. */
data class ChatRow(val id: Int, val app: String, val title: String, val live: Boolean = true)

enum class CallState { RINGING, ACTIVE, IDLE }

/** Messages handset → phone, parsed. */
sealed interface HandsetCommand {
    data class Hello(val version: String, val handsetName: String) : HandsetCommand
    data class Ping(val token: String) : HandsetCommand
    data object Pong : HandsetCommand
    data object Sync : HandsetCommand
    data object Answer : HandsetCommand
    data object Reject : HandsetCommand
    data object Silence : HandsetCommand
    data class Reply(val id: Int, val text: String) : HandsetCommand
    data class Read(val id: Int) : HandsetCommand
    data class Dismiss(val id: Int) : HandsetCommand
    /** Search the phone's contacts for a new SMS; answered with FOUND. */
    data class Find(val token: String, val query: String) : HandsetCommand
    /** New WhatsApp message to recent chat [chatId] (from CHATS). */
    data class SendChat(val chatId: Int, val text: String) : HandsetCommand
    /** New SMS to [number]. */
    data class SendSms(val number: String, val text: String) : HandsetCommand
    data class Unknown(val line: String) : HandsetCommand

    companion object {
        fun parse(line: String): HandsetCommand {
            val f = Wire.split(line)
            fun at(i: Int) = f.getOrElse(i) { "" }
            fun id() = at(1).toIntOrNull()
            return when (f[0]) {
                "HELLO" -> Hello(at(1), at(2))
                "PING" -> Ping(at(1))
                "PONG" -> Pong
                "SYNC" -> Sync
                "ANSWER" -> Answer
                "REJECT" -> Reject
                "SILENCE" -> Silence
                "REPLY" -> id()?.let { Reply(it, at(2)) }
                "READ" -> id()?.let { Read(it) }
                "DISMISS" -> id()?.let { Dismiss(it) }
                "FIND" -> Find(at(1), at(2))
                "SEND" -> when (at(1)) {
                    "CHAT" -> at(2).toIntOrNull()?.let { SendChat(it, at(3)) }
                    "SMS" -> at(2).takeIf { it.isNotBlank() }?.let { SendSms(it, at(3)) }
                    else -> null
                }
                else -> null
            } ?: Unknown(line)
        }
    }
}
