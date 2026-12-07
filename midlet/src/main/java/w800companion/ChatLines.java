package w800companion;

import java.util.Vector;

/**
 * The messages of one chat, as sent in the NOTIF {@code chat} field
 * (see docs/PROTOCOL.md): one message per line, each line
 * {@code who TAB sender TAB text}, where {@code who} is {@code m} for our
 * own messages and {@code o} for everybody else.
 *
 * <p>UI-free so it can be unit tested on the desktop JVM.</p>
 */
public final class ChatLines {

    /** One message. */
    public static final class Msg {
        public final boolean me;
        public final String sender;
        public final String text;

        public Msg(boolean me, String sender, String text) {
            this.me = me;
            this.sender = sender;
            this.text = text;
        }
    }

    private ChatLines() {
    }

    /** Parses the chat field; returns a Vector of {@link Msg} (empty when there is none). */
    public static Vector parse(String field) {
        Vector out = new Vector();
        if (field == null || field.length() == 0) {
            return out;
        }
        int start = 0;
        while (start <= field.length()) {
            int nl = field.indexOf('\n', start);
            String line = nl >= 0 ? field.substring(start, nl) : field.substring(start);
            Msg m = parseLine(line);
            if (m != null) {
                out.addElement(m);
            }
            if (nl < 0) {
                break;
            }
            start = nl + 1;
        }
        return out;
    }

    private static Msg parseLine(String line) {
        int t1 = line.indexOf('\t');
        if (t1 < 0) {
            return line.length() > 0 ? new Msg(false, "", line) : null;
        }
        int t2 = line.indexOf('\t', t1 + 1);
        String who = line.substring(0, t1);
        String sender = t2 >= 0 ? line.substring(t1 + 1, t2) : line.substring(t1 + 1);
        String text = t2 >= 0 ? line.substring(t2 + 1) : "";
        return new Msg("m".equals(who), sender, text);
    }

    /**
     * The messages of a notification: the chat field when the Android app
     * sent one, otherwise (older Android app, or a plain notification) every
     * text line as a message from the notification's title.
     */
    public static Vector of(Notif n) {
        Vector chat = parse(n.chat);
        if (!chat.isEmpty()) {
            return chat;
        }
        Vector out = new Vector();
        String text = n.text != null ? n.text : "";
        int start = 0;
        while (start <= text.length()) {
            int nl = text.indexOf('\n', start);
            String line = nl >= 0 ? text.substring(start, nl) : text.substring(start);
            if (line.length() > 0) {
                out.addElement(new Msg(false, out.isEmpty() ? n.title : "", line));
            }
            if (nl < 0) {
                break;
            }
            start = nl + 1;
        }
        return out;
    }

    /** The last {@code count} messages. */
    public static Vector last(Vector msgs, int count) {
        Vector out = new Vector();
        for (int i = msgs.size() > count ? msgs.size() - count : 0; i < msgs.size(); i++) {
            out.addElement(msgs.elementAt(i));
        }
        return out;
    }
}
