package w800companion;

import java.util.Hashtable;
import java.util.Vector;

/**
 * Turns the flat list of notifications into the rows of the main screen:
 * one section ("inbox") per app with a header showing the unread count,
 * followed by one row per chat.
 *
 * <pre>
 *   Missed calls (1)      only when there are missed calls, always on top
 *     Anna  14:20
 *   WhatsApp (3)
 *     Anna (2): Bel je straks?
 *     Family: Piet: Etenstijd
 *   SMS (1)
 *     KPN: Je bundel is bijna op
 * </pre>
 *
 * Selecting a header folds or unfolds its section. Pure CLDC code with no
 * UI classes, so it is unit tested on the desktop JVM.
 */
public final class Inbox {

    public static final String CALLS = "CALL";

    /** Fixed section order; any other app follows in order of appearance. */
    private static final String[] ORDER = {CALLS, "WA", "WAB", "SIG", "SMS"};

    private static final int MAX_LABEL = 60;

    /** One row of the main list. */
    public static final class Row {
        /** True for a section header, false for a chat row. */
        public final boolean header;
        /** Section key (the notification's app tag). */
        public final String section;
        /** The chat for a chat row, null for a header. */
        public final Notif notif;
        public final String label;
        /** For headers: whether the section is folded. */
        public final boolean folded;

        Row(boolean header, String section, Notif notif, String label, boolean folded) {
            this.header = header;
            this.section = section;
            this.notif = notif;
            this.label = label;
            this.folded = folded;
        }

        /** Stable identity, used to keep the selection when the list is rebuilt. */
        public String key() {
            return header ? "H:" + section : "N:" + notif.id;
        }
    }

    private final Hashtable folded = new Hashtable();

    public void toggle(String section) {
        if (folded.containsKey(section)) {
            folded.remove(section);
        } else {
            folded.put(section, Boolean.TRUE);
        }
    }

    public boolean isFolded(String section) {
        return folded.containsKey(section);
    }

    /**
     * Builds the rows.
     *
     * @param notifs Vector of {@link Notif}, newest first; that order is kept inside each section
     * @return Vector of {@link Row}
     */
    public Vector rows(Vector notifs) {
        Vector sections = new Vector();
        for (int i = 0; i < ORDER.length; i++) {
            if (hasSection(notifs, ORDER[i])) {
                sections.addElement(ORDER[i]);
            }
        }
        for (int i = 0; i < notifs.size(); i++) {
            String app = ((Notif) notifs.elementAt(i)).app;
            if (!sections.contains(app)) {
                sections.addElement(app);
            }
        }

        Vector rows = new Vector();
        for (int s = 0; s < sections.size(); s++) {
            String section = (String) sections.elementAt(s);
            boolean isFolded = isFolded(section);
            int count = 0;
            Vector chats = new Vector();
            for (int i = 0; i < notifs.size(); i++) {
                Notif n = (Notif) notifs.elementAt(i);
                if (section.equals(n.app)) {
                    chats.addElement(n);
                    count += CALLS.equals(section) ? 1 : n.count;
                }
            }
            String title = sectionName(section);
            rows.addElement(new Row(true, section, null, count > 0 ? title + " (" + count + ")" : title, isFolded));
            if (!isFolded) {
                for (int i = 0; i < chats.size(); i++) {
                    Notif n = (Notif) chats.elementAt(i);
                    rows.addElement(new Row(false, section, n, chatLabel(n), false));
                }
            }
        }
        return rows;
    }

    /** Total number of unread messages (missed calls not included). */
    public static int unread(Vector notifs) {
        int total = 0;
        for (int i = 0; i < notifs.size(); i++) {
            Notif n = (Notif) notifs.elementAt(i);
            if (!CALLS.equals(n.app)) {
                total += n.count;
            }
        }
        return total;
    }

    public static String sectionName(String app) {
        if (CALLS.equals(app)) {
            return T.t("Missed calls");
        }
        if ("WA".equals(app)) {
            return "WhatsApp";
        }
        if ("WAB".equals(app)) {
            return "WhatsApp Business";
        }
        if ("SIG".equals(app)) {
            return "Signal";
        }
        if ("SMS".equals(app)) {
            return "SMS";
        }
        if ("TEST".equals(app)) {
            return T.t("Test");
        }
        return app;
    }

    /** "Anna (2): Bel je straks?" for chats, "Anna  14:20" for missed calls. */
    public static String chatLabel(Notif n) {
        StringBuffer b = new StringBuffer();
        if (CALLS.equals(n.app)) {
            b.append(firstLine(n.text));
            if (n.time.length() > 0) {
                b.append("  ").append(n.time);
            }
        } else {
            b.append(n.title);
            if (n.count > 1) {
                b.append(" (").append(n.count).append(')');
            }
            String preview = n.preview();
            if (preview.length() > 0) {
                b.append(": ").append(preview);
            }
        }
        String s = b.toString();
        return s.length() > MAX_LABEL ? s.substring(0, MAX_LABEL - 1) + "~" : s;
    }

    private static boolean hasSection(Vector notifs, String section) {
        for (int i = 0; i < notifs.size(); i++) {
            if (section.equals(((Notif) notifs.elementAt(i)).app)) {
                return true;
            }
        }
        return false;
    }

    private static String firstLine(String s) {
        if (s == null) {
            return "";
        }
        int nl = s.indexOf('\n');
        return nl >= 0 ? s.substring(0, nl) : s;
    }
}
