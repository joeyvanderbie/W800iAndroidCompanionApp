package io.github.w800companion.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPolicyTest {
    private val now = 1_800_000_000_000L
    private val minute = 60_000L

    @Test
    fun alertsOncePerNewMessage() {
        val p = AlertPolicy()
        assertTrue(p.shouldAlert("chat", now - minute, now))
        assertFalse("re-post of the same message", p.shouldAlert("chat", now - minute, now + 5 * minute))
        assertTrue("a newer message", p.shouldAlert("chat", now + 6 * minute, now + 6 * minute))
    }

    @Test
    fun oldMessagesNeverAlert() {
        // e.g. the app was restarted and WhatsApp re-posts this morning's chat
        assertFalse(AlertPolicy().shouldAlert("chat", now - 3 * 60 * minute, now))
    }

    @Test
    fun chatsAreIndependent() {
        val p = AlertPolicy()
        assertTrue(p.shouldAlert("anna", now, now))
        assertTrue(p.shouldAlert("family", now, now))
    }

    @Test
    fun unknownTimeDoesNotAlert() {
        assertFalse(AlertPolicy().shouldAlert("chat", 0, now))
    }
}
