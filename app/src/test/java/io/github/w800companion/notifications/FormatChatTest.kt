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
    fun chatFieldKeepsLongMessagesWhole() {
        val long = "woord ".repeat(150).trim() // ~900 characters, longer than the old 200 limit
        val field = NotificationExtractor.chatField(listOf(ChatLine("Anita", long, false)), "Benny en Anita", "You")
        assertEquals("o\tAnita\t$long", field)
    }

    @Test
    fun chatFieldDropsOldestWhenTooLong() {
        val lines = (1..10).map { ChatLine("Anna", "message $it " + "x".repeat(500), fromMe = false) }
        val field = NotificationExtractor.chatField(lines, title = "Anna", meLabel = "You")
        assertTrue("field too long: ${field.length}", field.length <= NotificationExtractor.MAX_CHAT_TOTAL)
        val texts = field.split("\n").map { it.split("\t")[2] }
        assertTrue("newest message kept whole", texts.last() == "message 10 " + "x".repeat(500))
        assertTrue("oldest message dropped", texts.none { it.startsWith("message 1 ") })
    }

    @Test
    fun dateLooksLikeTheW800iSmsScreen() {
        val millis = java.util.GregorianCalendar(2026, 11, 7, 8, 42).timeInMillis
        assertEquals("07-Dec-26 08:42", NotificationExtractor.formatDate(millis))
    }
}
