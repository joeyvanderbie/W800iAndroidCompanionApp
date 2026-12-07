package io.github.w800companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MidletInstallerTest {
    @Test
    fun readsVersionFromJad() {
        val jad = "MIDlet-1: W800 Companion,/icon.png,w800companion.CompanionMidlet\r\n" +
            "MIDlet-Name: W800 Companion\r\nMIDlet-Version: 1.1.0\r\nMIDlet-Jar-Size: 21000\r\n"
        assertEquals("1.1.0", MidletInstaller.parseMidletVersion(jad))
    }

    @Test
    fun missingVersionIsNull() {
        assertNull(MidletInstaller.parseMidletVersion("MIDlet-Name: W800 Companion\n"))
        assertNull(MidletInstaller.parseMidletVersion("MIDlet-Version:   \n"))
    }
}
