package w800companion;

import java.util.Vector;

/**
 * Encoding and decoding of protocol lines (see docs/PROTOCOL.md).
 *
 * <p>Written for CLDC 1.1 / Java 1.3: no generics, no StringBuilder,
 * no String.split. UTF-8 conversion is done by hand because not every
 * CLDC implementation guarantees a "UTF-8" charset.</p>
 */
public final class Codec {

    public static final char SEPARATOR = '|';

    private Codec() {
    }

    /** Escapes a single field value. */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuffer b = new StringBuffer(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\':
                    b.append("\\\\");
                    break;
                case '|':
                    b.append("\\p");
                    break;
                case '\n':
                    b.append("\\n");
                    break;
                case '\r':
                    break; // dropped
                default:
                    b.append(c);
            }
        }
        return b.toString();
    }

    /** Joins (and escapes) fields into one protocol line, without the trailing LF. */
    public static String join(String[] fields) {
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                b.append(SEPARATOR);
            }
            b.append(escape(fields[i]));
        }
        return b.toString();
    }

    /** Splits a protocol line (without LF) into unescaped fields. */
    public static String[] split(String line) {
        Vector fields = new Vector();
        StringBuffer cur = new StringBuffer();
        int n = line.length();
        for (int i = 0; i < n; i++) {
            char c = line.charAt(i);
            if (c == '\\') {
                if (i + 1 >= n) {
                    break; // lone trailing backslash: drop it
                }
                char e = line.charAt(++i);
                if (e == 'p') {
                    cur.append('|');
                } else if (e == 'n') {
                    cur.append('\n');
                } else {
                    cur.append(e);
                }
            } else if (c == SEPARATOR) {
                fields.addElement(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        fields.addElement(cur.toString());
        String[] out = new String[fields.size()];
        fields.copyInto(out);
        return out;
    }

    /**
     * Normalizes a Bluetooth address typed by the user ("a1:b2:c3:d4:e5:f6",
     * "A1-B2-...", "a1b2c3d4e5f6") to the JSR-82 form "A1B2C3D4E5F6".
     * Returns null when it is not 12 hexadecimal digits.
     */
    public static String normalizeAddress(String input) {
        if (input == null) {
            return null;
        }
        StringBuffer b = new StringBuffer(12);
        for (int i = 0; i < input.length(); i++) {
            char c = Character.toUpperCase(input.charAt(i));
            if ((c >= '0' && c <= '9') || (c >= 'A' && c <= 'F')) {
                b.append(c);
            } else if (c != ':' && c != '-' && c != ' ' && c != '.') {
                return null;
            }
        }
        return b.length() == 12 ? b.toString() : null;
    }

    /**
     * Splits a table field (rows separated by LF, columns by TAB), as used by
     * FAVS, FOUND and CHATS. Returns a Vector of String[]; empty rows are skipped.
     */
    public static Vector rows(String field) {
        Vector out = new Vector();
        if (field == null || field.length() == 0) {
            return out;
        }
        int start = 0;
        while (start <= field.length()) {
            int nl = field.indexOf('\n', start);
            String line = nl >= 0 ? field.substring(start, nl) : field.substring(start);
            if (line.length() > 0) {
                Vector cols = new Vector();
                int c = 0;
                while (true) {
                    int tab = line.indexOf('\t', c);
                    cols.addElement(tab >= 0 ? line.substring(c, tab) : line.substring(c));
                    if (tab < 0) {
                        break;
                    }
                    c = tab + 1;
                }
                String[] row = new String[cols.size()];
                cols.copyInto(row);
                out.addElement(row);
            }
            if (nl < 0) {
                break;
            }
            start = nl + 1;
        }
        return out;
    }

    /** Returns field {@code i} or "" when the line is too short. */
    public static String field(String[] fields, int i) {
        return i < fields.length ? fields[i] : "";
    }

    /** Encodes a string as UTF-8 (BMP only; surrogates become '?'). */
    public static byte[] toUtf8(String s) {
        int n = s.length();
        byte[] buf = new byte[n * 3];
        int p = 0;
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c < 0x80) {
                buf[p++] = (byte) c;
            } else if (c < 0x800) {
                buf[p++] = (byte) (0xC0 | (c >> 6));
                buf[p++] = (byte) (0x80 | (c & 0x3F));
            } else if (c >= 0xD800 && c <= 0xDFFF) {
                buf[p++] = (byte) '?';
            } else {
                buf[p++] = (byte) (0xE0 | (c >> 12));
                buf[p++] = (byte) (0x80 | ((c >> 6) & 0x3F));
                buf[p++] = (byte) (0x80 | (c & 0x3F));
            }
        }
        byte[] out = new byte[p];
        System.arraycopy(buf, 0, out, 0, p);
        return out;
    }

    /** Decodes UTF-8. Invalid or 4-byte sequences become '?'. */
    public static String fromUtf8(byte[] b, int off, int len) {
        StringBuffer sb = new StringBuffer(len);
        int i = off;
        int end = off + len;
        while (i < end) {
            int c = b[i] & 0xFF;
            if (c < 0x80) {
                sb.append((char) c);
                i++;
            } else if ((c & 0xE0) == 0xC0 && i + 1 < end && isCont(b[i + 1])) {
                sb.append((char) (((c & 0x1F) << 6) | (b[i + 1] & 0x3F)));
                i += 2;
            } else if ((c & 0xF0) == 0xE0 && i + 2 < end && isCont(b[i + 1]) && isCont(b[i + 2])) {
                sb.append((char) (((c & 0x0F) << 12) | ((b[i + 1] & 0x3F) << 6) | (b[i + 2] & 0x3F)));
                i += 3;
            } else {
                sb.append('?');
                i++;
                while (i < end && isCont(b[i])) {
                    i++; // skip rest of an unsupported/invalid sequence
                }
            }
        }
        return sb.toString();
    }

    private static boolean isCont(byte b) {
        return (b & 0xC0) == 0x80;
    }
}
