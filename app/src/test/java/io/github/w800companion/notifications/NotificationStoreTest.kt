package io.github.w800companion.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationStoreTest {

    private fun n(key: String, text: String = "hi", title: String = "Anna") =
        ForwardedNotification(key = key, app = "WA", title = title, text = text, time = "12:00")

    @Test
    fun sameKeyKeepsIdAndReportsContentChanges() {
        val store = NotificationStore()
        val first = store.upsert(n("k1"))
        assertTrue(first.changed)
        val repost = store.upsert(n("k1"))
        assertEquals(first.entry.id, repost.entry.id)
        assertFalse("identical repost must not buzz", repost.changed)
        val update = store.upsert(n("k1", text = "hi\nnew message"))
        assertEquals(first.entry.id, update.entry.id)
        assertTrue(update.changed)
        val countOnly = store.upsert(n("k1", text = "hi\nnew message").copy(count = 2))
        assertTrue("a changed unread count must be sent", countOnly.changed)
    }

    @Test
    fun evictsOldestBeyondLimit() {
        val store = NotificationStore(maxEntries = 2)
        val a = store.upsert(n("a")).entry
        store.upsert(n("b"))
        val c = store.upsert(n("c"))
        assertEquals(listOf(a.id), c.evicted.map { it.id })
        assertNull(store.byId(a.id))
        assertEquals(listOf("b", "c"), store.snapshot().map { it.n.key })
    }

    @Test
    fun idsAreUniqueAndRemovable() {
        val store = NotificationStore()
        val ids = (1..50).map { store.upsert(n("k$it")).entry.id }
        assertEquals(ids.size, ids.toSet().size)
        val removed = store.remove("k50")
        assertEquals(ids.last(), removed?.id)
        assertNull(store.byId(ids.last()))
    }

    @Test
    fun retainOnlyKeepsSyntheticEntries() {
        val store = NotificationStore()
        store.upsert(n("gone"))
        store.upsert(n("kept"))
        store.upsert(n(NotificationStore.SYNTHETIC_PREFIX + "CALL:1"))
        val removed = store.retainOnly(setOf("kept"))
        assertEquals(listOf("gone"), removed.map { it.n.key })
        assertEquals(2, store.snapshot().size)
    }

    @Test
    fun flagsReflectCapabilities() {
        val store = NotificationStore()
        val plain = store.upsert(n("p")).entry
        assertEquals("", plain.flags(alert = false))
        assertEquals("N", plain.flags(alert = true))
        val test = store.upsert(n("t").copy(localReply = true)).entry
        assertEquals("RN", test.flags(alert = true))
        val synthetic = store.upsert(n(NotificationStore.SYNTHETIC_PREFIX + "TEST:1").copy(localReply = true)).entry
        assertEquals("own entries can be marked read", "RMN", synthetic.flags(alert = true))
    }
}
