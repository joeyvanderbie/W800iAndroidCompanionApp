package w800companion;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/** Runs the MIDlet codec (compiled for CLDC) against the shared protocol test vectors. */
public class CodecTest {

    private static List<String> vectors() throws IOException {
        String path = System.getProperty("vectors");
        assertTrue("system property 'vectors' must point at docs/protocol-test-vectors.txt", path != null);
        return Files.readAllLines(Paths.get(path), StandardCharsets.UTF_8);
    }

    private static String unpercent(String s) {
        return s.replace("%0A", "\n").replace("%0D", "\r").replace("%09", "\t").replace("%25", "%");
    }

    @Test
    public void sharedVectors() throws IOException {
        int checked = 0;
        for (String row : vectors()) {
            if (row.isEmpty() || row.startsWith("#")) {
                continue;
            }
            String[] cols = row.split("\t", -1);
            String kind = cols[0];
            String line = cols[1];
            String[] fields = new String[cols.length - 2];
            for (int i = 0; i < fields.length; i++) {
                fields[i] = unpercent(cols[i + 2]);
            }
            if (kind.equals("both") || kind.equals("decode")) {
                assertArrayEquals("decode " + line, fields, Codec.split(line));
            }
            if (kind.equals("both") || kind.equals("encode")) {
                assertEquals("encode " + Arrays.toString(fields), line, Codec.join(fields));
            }
            checked++;
        }
        assertTrue("expected test vectors", checked >= 10);
    }

    @Test
    public void utf8MatchesJdkForBmpText() {
        String s = "Hoi! é ë ü ß € Ωμέγα Привет 中文 \\|";
        byte[] ours = Codec.toUtf8(s);
        assertArrayEquals(s.getBytes(StandardCharsets.UTF_8), ours);
        assertEquals(s, Codec.fromUtf8(ours, 0, ours.length));
    }

    @Test
    public void utf8ReplacesUnsupportedSequences() {
        byte[] emoji = "a😀b".getBytes(StandardCharsets.UTF_8); // 4-byte sequence
        assertEquals("a?b", Codec.fromUtf8(emoji, 0, emoji.length));
        byte[] broken = {(byte) 'x', (byte) 0xC3}; // truncated 2-byte sequence
        assertEquals("x?", Codec.fromUtf8(broken, 0, broken.length));
        assertEquals("a?b", new String(Codec.toUtf8("a\uD83Db"), StandardCharsets.UTF_8));
    }

    @Test
    public void missingFieldsAreEmpty() {
        String[] f = Codec.split("CALL|IDLE");
        assertEquals("IDLE", Codec.field(f, 1));
        assertEquals("", Codec.field(f, 3));
    }

    @Test
    public void normalizesTypedBluetoothAddresses() {
        assertEquals("A1B2C3D4E5F6", Codec.normalizeAddress("a1:b2:c3:d4:e5:f6"));
        assertEquals("A1B2C3D4E5F6", Codec.normalizeAddress(" A1-B2-C3-D4-E5-F6 "));
        assertEquals("A1B2C3D4E5F6", Codec.normalizeAddress("a1b2c3d4e5f6"));
        assertEquals(null, Codec.normalizeAddress("a1:b2:c3"));
        assertEquals(null, Codec.normalizeAddress("g1:b2:c3:d4:e5:f6"));
        assertEquals(null, Codec.normalizeAddress(null));
    }

    @Test
    public void splitsTables() {
        java.util.Vector rows = Codec.rows("Anna de Vries\tMobile\t+31612345678\n\nPiet\t\t020");
        assertEquals(2, rows.size());
        assertArrayEquals(new String[] {"Anna de Vries", "Mobile", "+31612345678"}, (String[]) rows.elementAt(0));
        assertArrayEquals(new String[] {"Piet", "", "020"}, (String[]) rows.elementAt(1));
        assertEquals(0, Codec.rows("").size());
    }
}
