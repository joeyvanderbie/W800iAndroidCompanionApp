package io.github.w800companion.notifications

/**
 * Decides whether a notification update is a *new message* that should make
 * the W800i buzz and pop up.
 *
 * Messaging apps re-post their notifications all the time (WhatsApp does so
 * while it checks for new messages, after a sync, ...), and after Android
 * restarted this app it no longer knows what it already reported. Comparing
 * content alone therefore made the hidden W800i pop up every few minutes.
 *
 * Rule: alert only when the newest message of the chat is
 * - newer than the newest message already alerted for that chat, and
 * - at most [maxAgeMs] old (older messages are being re-posted, not received).
 */
class AlertPolicy(private val maxAgeMs: Long = 10 * 60 * 1000L) {

    private val lastAlerted = HashMap<String, Long>()

    @Synchronized
    fun shouldAlert(key: String, newestMessageAt: Long, now: Long): Boolean {
        if (newestMessageAt <= 0) return false
        if (now - newestMessageAt > maxAgeMs) return false
        val previous = lastAlerted[key] ?: 0L
        if (newestMessageAt <= previous) return false
        lastAlerted[key] = newestMessageAt
        return true
    }
}
