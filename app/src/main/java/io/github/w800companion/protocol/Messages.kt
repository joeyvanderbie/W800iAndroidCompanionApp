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
}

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
                else -> null
            } ?: Unknown(line)
        }
    }
}
