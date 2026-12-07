package io.github.w800companion.notifications

import io.github.w800companion.notifications.NotificationExtractor.ChatLine
import org.junit.Assert.assertEquals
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
}
