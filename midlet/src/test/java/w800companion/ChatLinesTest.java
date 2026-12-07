package w800companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Vector;

import org.junit.Test;

public class ChatLinesTest {

    private static ChatLines.Msg at(Vector v, int i) {
        return (ChatLines.Msg) v.elementAt(i);
    }

    @Test
    public void parsesSenderAndDirection() {
        Vector v = ChatLines.parse("o\tAnna\tHoi!\nm\tYou\tBen onderweg\no\tAnna\tTot zo");
        assertEquals(3, v.size());
        assertFalse(at(v, 0).me);
        assertEquals("Anna", at(v, 0).sender);
        assertEquals("Hoi!", at(v, 0).text);
        assertTrue(at(v, 1).me);
        assertEquals("You", at(v, 1).sender);
        assertEquals("Tot zo", at(v, 2).text);
    }

    @Test
    public void emptyOrMissingFieldGivesNoMessages() {
        assertEquals(0, ChatLines.parse("").size());
        assertEquals(0, ChatLines.parse(null).size());
    }

    @Test
    public void fallsBackToTextLinesWithoutChatField() {
        Notif n = new Notif();
        n.title = "KPN";
        n.text = "Je bundel is bijna op\nKijk in de app";
        n.chat = "";
        Vector v = ChatLines.of(n);
        assertEquals(2, v.size());
        assertEquals("KPN", at(v, 0).sender);
        assertEquals("", at(v, 1).sender);
        assertFalse(at(v, 1).me);
    }

    @Test
    public void lastKeepsTheNewest() {
        Vector v = ChatLines.parse("o\tA\t1\no\tA\t2\no\tA\t3\no\tA\t4");
        Vector last = ChatLines.last(v, 2);
        assertEquals(2, last.size());
        assertEquals("3", at(last, 0).text);
        assertEquals("4", at(last, 1).text);
        assertEquals(4, ChatLines.last(v, 10).size());
    }
}
