package io.github.w800companion.notifications

import io.github.w800companion.notifications.NotificationExtractor.ChatLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatChatTest {

    @Test
    fun oneToOneChatOnlyPrefixesOwnMessages() {
        val text = NotificationExtractor.formatChat(
            listOf(
                ChatLine("Anna", "Hoi!", fromMe = false),
                ChatLine(null, "Hey", fromMe = true),
                ChatLine("Anna", "Bel je straks?", fromMe = false),
            ),
            title = "Anna",
            isGroup = false,
            meLabel = "Me",
        )
        assertEquals("Hoi!\nMe: Hey\nBel je straks?", text)
    }

    @Test
    fun groupChatPrefixesEverySender() {
        val text = NotificationExtractor.formatChat(
            listOf(ChatLine("Piet", "Eten!", false), ChatLine("Anna", "Kom eraan", false)),
            title = "Family",
            isGroup = true,
            meLabel = "Me",
        )
        assertEquals("Piet: Eten!\nAnna: Kom eraan", text)
    }

    @Test
    fun unreadCountsMessagesAfterOurLastOne() {
        val other = ChatLine("Anna", "x", fromMe = false)
        val me = ChatLine(null, "y", fromMe = true)
        assertEquals(3, NotificationExtractor.unreadCount(listOf(other, other, other)))
        assertEquals(2, NotificationExtractor.unreadCount(listOf(other, me, other, other)))
        assertEquals(0, NotificationExtractor.unreadCount(listOf(other, me)))
    }

    @Test
    fun chatFieldMarksDirectionAndSender() {
        val field = NotificationExtractor.chatField(
            listOf(
                ChatLine("Anna", "Hoi!\nHoe gaat het?", fromMe = false),
                ChatLine(null, "Goed \uD83D\uDE00", fromMe = true),
            ),
            title = "Anna",
            meLabel = "You",
        )
        assertEquals("o\tAnna\tHoi! Hoe gaat het?\nm\tYou\tGoed *", field)
    }

    @Test
    fun chatFieldDropsOldestWhenTooLong() {
        val lines = (1..10).map { ChatLine("Anna", "message $it " + "x".repeat(150), fromMe = false) }
        val field = NotificationExtractor.chatField(lines, title = "Anna", meLabel = "You")
        assertTrue("field too long: ${field.length}", field.length <= 900)
        val texts = field.split("\n").map { it.split("\t")[2] }
        assertTrue("newest message kept", texts.last().startsWith("message 10 "))
        assertTrue("oldest message dropped", texts.none { it.startsWith("message 1 ") })
    }
}
