package io.github.w800companion.protocol

/**
 * Line encoding shared with the MIDlet (`midlet/.../Codec.java`).
 * See docs/PROTOCOL.md for the format.
 */
object Wire {
    const val PROTOCOL_VERSION = "1"
    const val SERVICE_NAME = "W800 Companion"

    /** RFCOMM service UUID; the MIDlet searches for exactly this UUID. */
    val SERVICE_UUID: java.util.UUID = java.util.UUID.fromString("ea7d8d83-09a2-44c3-8b7d-d12b6f897e9d")

    fun escape(value: String): String = buildString(value.length + 8) {
        for (c in value) {
            when (c) {
                '\\' -> append("\\\\")
                '|' -> append("\\p")
                '\n' -> append("\\n")
                '\r' -> Unit // dropped
                else -> append(c)
            }
        }
    }

    fun join(vararg fields: String): String = fields.joinToString("|") { escape(it) }

    fun split(line: String): List<String> {
        val fields = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' -> {
                    if (i + 1 >= line.length) break // lone trailing backslash: drop it
                    i++
                    when (val e = line[i]) {
                        'p' -> cur.append('|')
                        'n' -> cur.append('\n')
                        else -> cur.append(e)
                    }
                }
                c == '|' -> {
                    fields += cur.toString()
                    cur.setLength(0)
                }
                else -> cur.append(c)
            }
            i++
        }
        fields += cur.toString()
        return fields
    }
}
