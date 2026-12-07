package io.github.w800companion.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentChatsTest {

    @Test
    fun newestChatFirstAndIdsStay() {
        val chats = RecentChats<String>()
        assertTrue(chats.remember("WA", "Anna", "a1", 100))
        assertTrue(chats.remember("WA", "Family", "f1", 200))
        assertEquals(listOf("Family", "Anna"), chats.list().map { it.title })
        val annaId = chats.list().first { it.title == "Anna" }.id
        assertTrue("Anna moves to the top", chats.remember("WA", "Anna", "a2", 300))
        assertEquals(listOf("Anna", "Family"), chats.list().map { it.title })
        assertEquals(annaId, chats.list().first().id)
        assertEquals("newest action is kept", "a2", chats.byId(annaId)?.action)
    }

    @Test
    fun repostWithoutChangeDoesNotChangeTheList() {
        val chats = RecentChats<String>()
        chats.remember("WA", "Anna", "a1", 100)
        assertFalse(chats.remember("WA", "Anna", "a1", 100))
    }

    @Test
    fun keepsOnlyTheMostRecentChats() {
        val chats = RecentChats<String>(maxChats = 2)
        chats.remember("WA", "A", "a", 1)
        chats.remember("WA", "B", "b", 2)
        chats.remember("WA", "C", "c", 3)
        assertEquals(listOf("C", "B"), chats.list().map { it.title })
        assertNull(chats.byId(1))
    }
}
