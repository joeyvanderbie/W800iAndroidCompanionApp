package io.github.w800companion.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HandsetTextTest {

    @Test
    fun keepsLatinAccentsAndEuro() {
        assertEquals("Café één € 5", HandsetText.simplify("Café één € 5"))
    }

    @Test
    fun keepsGreekAndCyrillic() {
        assertEquals("Γεια Привет", HandsetText.simplify("Γεια Привет"))
    }

    @Test
    fun replacesEmojiRunsWithOneStar() {
        assertEquals("Top * thanks", HandsetText.simplify("Top 👍🏽🎉 thanks"))
        assertEquals("I * you", HandsetText.simplify("I ❤️ you"))
        // ZWJ family sequence becomes a single star
        assertEquals("*", HandsetText.simplify("👨‍👩‍👧"))
    }

    @Test
    fun replacesTypographicPunctuation() {
        assertEquals("\"Hi\" - it's... ok", HandsetText.simplify("“Hi” — it’s… ok"))
    }

    @Test
    fun dropsCarriageReturnsAndTrims() {
        assertEquals("a\nb", HandsetText.simplify("  a\r\nb  "))
    }

    @Test
    fun textKeepsTheMostRecentEnd() {
        val long = "x".repeat(1000) + "END"
        val t = HandsetText.text(long)
        assertEquals(HandsetText.MAX_TEXT, t.length)
        assertTrue(t.startsWith("~"))
        assertTrue(t.endsWith("END"))
    }

    @Test
    fun titleIsSingleLineAndShort() {
        val t = HandsetText.title("Family\ngroup " + "y".repeat(100))
        assertTrue(!t.contains('\n'))
        assertEquals(HandsetText.MAX_TITLE, t.length)
    }
}
