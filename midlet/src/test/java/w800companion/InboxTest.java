package w800companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Vector;

import org.junit.Test;

public class InboxTest {

    private static Notif n(String id, String app, String title, String text, int count, String time) {
        Notif n = new Notif();
        n.id = id;
        n.app = app;
        n.title = title;
        n.text = text;
        n.flags = "";
        n.time = time;
        n.count = count;
        return n;
    }

    /** Newest first, as the MIDlet stores them. */
    private static Vector sample() {
        Vector v = new Vector();
        v.addElement(n("4", "WA", "Family", "Piet: Etenstijd | 18:00", 1, "14:05"));
        v.addElement(n("9", "CALL", "Missed call", "Anna\n+31612345678", 1, "14:20"));
        v.addElement(n("1", "SMS", "KPN", "Je bundel is bijna op", 1, "09:12"));
        v.addElement(n("3", "WA", "Anna", "Hoi!\nBel je straks?", 2, "14:02"));
        return v;
    }

    private static List<String> labels(Vector rows) {
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < rows.size(); i++) {
            Inbox.Row r = (Inbox.Row) rows.elementAt(i);
            out.add((r.header ? "# " : "  ") + r.label);
        }
        return out;
    }

    @Test
    public void groupsByAppWithMissedCallsOnTop() {
        List<String> rows = labels(new Inbox().rows(sample()));
        List<String> expected = new ArrayList<String>();
        expected.add("# Missed calls (1)");
        expected.add("  Anna  14:20");
        expected.add("# WhatsApp (3)");
        expected.add("  Family: Piet: Etenstijd | 18:00");
        expected.add("  Anna (2): Bel je straks?");
        expected.add("# SMS (1)");
        expected.add("  KPN: Je bundel is bijna op");
        assertEquals(expected, rows);
    }

    @Test
    public void noMissedCallsSectionWithoutMissedCalls() {
        Vector v = sample();
        v.removeElementAt(1);
        List<String> rows = labels(new Inbox().rows(v));
        assertEquals("# WhatsApp (3)", rows.get(0));
        for (String r : rows) {
            assertFalse(r, r.contains("Missed"));
        }
    }

    @Test
    public void foldingHidesTheChatsButKeepsTheHeader() {
        Inbox inbox = new Inbox();
        inbox.toggle("WA");
        Vector rows = inbox.rows(sample());
        List<String> labels = labels(rows);
        assertTrue(labels.contains("# WhatsApp (3)"));
        assertFalse(labels.contains("  Anna (2): Bel je straks?"));
        Inbox.Row header = (Inbox.Row) rows.elementAt(2);
        assertTrue(header.header && header.folded && header.section.equals("WA"));
        inbox.toggle("WA");
        assertEquals(7, inbox.rows(sample()).size());
    }

    @Test
    public void unknownAppsFollowTheKnownOnes() {
        Vector v = sample();
        v.insertElementAt(n("7", "TEST", "W800 Companion", "Test message", 1, "15:00"), 0);
        List<String> rows = labels(new Inbox().rows(v));
        assertEquals("# Test (1)", rows.get(rows.size() - 2));
    }

    @Test
    public void totalsAndKeys() {
        assertEquals(4, Inbox.unread(sample())); // 3 WhatsApp + 1 SMS, calls not counted
        Inbox.Row header = (Inbox.Row) new Inbox().rows(sample()).elementAt(0);
        assertEquals("H:CALL", header.key());
        Inbox.Row chat = (Inbox.Row) new Inbox().rows(sample()).elementAt(1);
        assertEquals("N:9", chat.key());
    }

    @Test
    public void chatWithOnlyOwnMessagesHasNoCount() {
        Vector v = new Vector();
        v.addElement(n("5", "WA", "Anna", "Me: Ok!", 0, "16:00"));
        List<String> rows = labels(new Inbox().rows(v));
        assertEquals("# WhatsApp", rows.get(0));
        assertEquals("  Anna: Me: Ok!", rows.get(1));
    }

    @Test
    public void longLabelsAreCut() {
        String label = Inbox.chatLabel(n("1", "SMS", "Bank", "x" + new String(new char[200]).replace('\0', 'y'), 1, ""));
        assertEquals(60, label.length());
        assertTrue(label.endsWith("~"));
    }

    @Test
    public void signalHasItsOwnInboxAfterWhatsApp() {
        Vector v = sample();
        v.insertElementAt(n("20", "SIG", "Kees", "Hoi via Signal", 1, "15:00"), 0);
        List<String> rows = labels(new Inbox().rows(v));
        int wa = rows.indexOf("# WhatsApp (3)");
        int sig = rows.indexOf("# Signal (1)");
        int sms = rows.indexOf("# SMS (1)");
        assertTrue(rows.toString(), wa >= 0 && sig > wa && sms > sig);
        assertEquals("  Kees: Hoi via Signal", rows.get(sig + 1));
    }
}
