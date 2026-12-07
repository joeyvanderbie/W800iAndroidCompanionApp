package io.github.w800companion.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewMessageProtocolTest {

    @Test
    fun parsesNewMessageCommands() {
        assertEquals(HandsetCommand.Find("3", "ann"), HandsetCommand.parse("FIND|3|ann"))
        assertEquals(HandsetCommand.SendChat(2, "Ik kom eraan"), HandsetCommand.parse("SEND|CHAT|2|Ik kom eraan"))
        assertEquals(HandsetCommand.SendSms("+31612345678", "Hoi \\p ok"), HandsetCommand.parse("SEND|SMS|+31612345678|Hoi \\\\p ok"))
        assertTrue(HandsetCommand.parse("SEND|SMS||text") is HandsetCommand.Unknown)
        assertTrue(HandsetCommand.parse("SEND|CHAT|x|text") is HandsetCommand.Unknown)
    }

    @Test
    fun buildsContactAndChatTables() {
        assertEquals(
            "FAVS|Anna de Vries\tMobile\t+31612345678\\nPiet\tWork\t020 1234567",
            Messages.favourites(listOf(ContactRow("Anna de Vries", "Mobile", "+31612345678"), ContactRow("Piet", "Work", "020 1234567"))),
        )
        assertEquals("FOUND|7|", Messages.found("7", emptyList()))
        assertEquals(
            "CHATS|2\tWA\tFamily\tL\\n3\tWA\tPiet\tP",
            Messages.chats(listOf(ChatRow(2, "WA", "Family"), ChatRow(3, "WA", "Piet", live = false))),
        )
        // tabs/newlines inside values can never break the table
        assertEquals("a b\tc d", Messages.table(listOf(listOf("a\tb", "c\nd"))))
    }
}
