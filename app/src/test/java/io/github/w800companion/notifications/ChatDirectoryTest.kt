package io.github.w800companion.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDirectoryTest {

    private class MemoryStorage : ChatDirectory.Storage {
        var data: String? = null
        override fun load() = data
        override fun save(data: String) {
            this.data = data
        }
    }

    @Test
    fun newestChatFirstWithStableIds() {
        val dir = ChatDirectory<String>(MemoryStorage())
        assertTrue(dir.remember("WA", "Anna", false, "a1", 100))
        assertTrue(dir.remember("WA", "Family", true, "f1", 200))
        assertEquals(listOf("Family", "Anna"), dir.list().map { it.title })
        val annaId = dir.list().last().id
        assertTrue(dir.remember("WA", "Anna", false, "a2", 300))
        assertEquals(annaId, dir.list().first().id)
        assertEquals("a2", dir.action(dir.list().first()))
    }

    @Test
    fun chatsSurviveARestartButLinksDoNot() {
        val storage = MemoryStorage()
        val dir = ChatDirectory<String>(storage)
        dir.remember("WA", "Anna", false, "a1", 100)
        dir.remember("WA", "Family", true, "f1", 200)

        val afterRestart = ChatDirectory<String>(storage)
        assertEquals(listOf("Family", "Anna"), afterRestart.list().map { it.title })
        assertEquals(dir.list().map { it.id }, afterRestart.list().map { it.id })
        assertTrue(afterRestart.list().first().isGroup)
        assertFalse("reply actions cannot be stored", afterRestart.isLive(afterRestart.list().first()))
        // a new message brings the link back, same id
        assertTrue(afterRestart.remember("WA", "Anna", false, "a2", 300))
        assertTrue(afterRestart.isLive(afterRestart.list().first()))
        // new chats get fresh ids after a restart
        afterRestart.remember("WA", "Piet", false, null, 400)
        assertEquals(3, afterRestart.list().map { it.id }.toSet().size)
    }

    @Test
    fun reportsChangesOnlyWhenTheHandsetListChanges() {
        val dir = ChatDirectory<String>(MemoryStorage())
        dir.remember("WA", "Anna", false, "a1", 100)
        assertFalse(dir.remember("WA", "Anna", false, "a1", 100))
        dir.forgetAction(dir.list().first())
        assertTrue("live state changed", dir.remember("WA", "Anna", false, "a1", 100))
    }

    @Test
    fun keepsTheMostRecentChats() {
        val dir = ChatDirectory<String>(MemoryStorage(), maxChats = 2)
        dir.remember("WA", "A", false, "a", 1)
        dir.remember("WA", "B", false, "b", 2)
        dir.remember("WA", "C", false, "c", 3)
        assertEquals(listOf("C", "B"), dir.list().map { it.title })
        assertNull(dir.byId(1))
    }

    @Test
    fun titlesWithSpecialCharactersRoundTrip() {
        val storage = MemoryStorage()
        ChatDirectory<String>(storage).remember("WA", "Benny | Anita \\ co", true, null, 5)
        assertEquals("Benny | Anita \\ co", ChatDirectory<String>(storage).list().single().title)
    }
}
