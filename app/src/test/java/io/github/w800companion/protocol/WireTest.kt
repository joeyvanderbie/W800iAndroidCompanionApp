package io.github.w800companion.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WireTest {

    private fun unpercent(s: String) =
        s.replace("%0A", "\n").replace("%0D", "\r").replace("%09", "\t").replace("%25", "%")

    @Test
    fun sharedVectors() {
        val path = System.getProperty("vectors") ?: error("system property 'vectors' not set")
        var checked = 0
        File(path).readLines(Charsets.UTF_8)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { row ->
                val cols = row.split("\t")
                val kind = cols[0]
                val line = cols[1]
                val fields = cols.drop(2).map(::unpercent)
                if (kind == "both" || kind == "decode") assertEquals("decode $line", fields, Wire.split(line))
                if (kind == "both" || kind == "encode") assertEquals("encode $fields", line, Wire.join(*fields.toTypedArray()))
                checked++
            }
        assertTrue("expected test vectors", checked >= 10)
    }

    @Test
    fun parsesHandsetCommands() {
        assertEquals(HandsetCommand.Reply(4, "Ben onderweg | 10 min"), HandsetCommand.parse("REPLY|4|Ben onderweg \\p 10 min"))
        assertEquals(HandsetCommand.Read(12), HandsetCommand.parse("READ|12"))
        assertEquals(HandsetCommand.Dismiss(3), HandsetCommand.parse("DISMISS|3"))
        assertEquals(HandsetCommand.Answer, HandsetCommand.parse("ANSWER"))
        assertEquals(HandsetCommand.Reject, HandsetCommand.parse("REJECT"))
        assertEquals(HandsetCommand.Silence, HandsetCommand.parse("SILENCE"))
        assertEquals(HandsetCommand.Sync, HandsetCommand.parse("SYNC"))
        assertEquals(HandsetCommand.Ping("7"), HandsetCommand.parse("PING|7"))
        assertEquals(
            HandsetCommand.Hello("1", "SonyEricssonW800i/R1BD001"),
            HandsetCommand.parse("HELLO|1|SonyEricssonW800i/R1BD001"),
        )
    }

    @Test
    fun malformedCommandsAreUnknown() {
        assertTrue(HandsetCommand.parse("REPLY|abc|hi") is HandsetCommand.Unknown)
        assertTrue(HandsetCommand.parse("READ") is HandsetCommand.Unknown)
        assertTrue(HandsetCommand.parse("FUTURE_THING|1|2") is HandsetCommand.Unknown)
        assertTrue(HandsetCommand.parse("") is HandsetCommand.Unknown)
    }

    @Test
    fun buildsPhoneMessages() {
        assertEquals("CALL|RINGING|+31612345678|Anna", Messages.call(CallState.RINGING, "+31612345678", "Anna"))
        assertEquals("NOTIF|3|WA|Anna|Hoi\\nDag|RMN|14:02|2||", Messages.notif(3, "WA", "Anna", "Hoi\nDag", "RMN", "14:02", 2))
        assertEquals(
            "NOTIF|3|WA|Anna|Hoi|RMN|14:02|1|o\tAnna\tHoi\\nm\tYou\tOk|07-Dec-26 14:02",
            Messages.notif(3, "WA", "Anna", "Hoi", "RMN", "14:02", 1, "o\tAnna\tHoi\nm\tYou\tOk", "07-Dec-26 14:02"),
        )
        assertEquals("REMOVE|9", Messages.remove(9))
        assertEquals("STATUS|Reply sent - ok", Messages.status("Reply sent – ok"))
    }
}
