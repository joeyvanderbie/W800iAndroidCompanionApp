package w800companion;

import java.util.Vector;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

/**
 * A chat drawn by hand on a white background, so it is readable with any
 * phone theme: other people's messages in grey bubbles on the left, our own
 * in green bubbles on the right, sender names in bold.
 *
 * <pre>
 *  ┌────────────────────────┐
 *  │ Anna                   │  header: name (large, bold)
 *  │ 07-Dec-26 14:02        │          date and time
 *  │┌─────────────┐         │
 *  ││Anna         │         │  other person: left, grey
 *  ││Hoi!         │         │
 *  │└─────────────┘         │
 *  │        ┌─────────────┐ │
 *  │        │         You │ │  own message: right, green
 *  │        │ Ben onderweg│ │
 *  │        └─────────────┘ │
 *  └────────────────────────┘
 * </pre>
 *
 * Joystick up/down scrolls (it opens at the newest message); the middle
 * button triggers the {@code fireCommand} (e.g. Reply). Soft keys are normal
 * Commands added by the caller.
 */
public final class ChatView extends Canvas {

    private static final int WHITE = 0xFFFFFF;
    private static final int HEADER_BG = 0x1E5AA8;
    private static final int HEADER_FG = 0xFFFFFF;
    private static final int HEADER_SUB = 0xC8D8F0;
    private static final int OTHER_BG = 0xECECEC;
    private static final int OTHER_BORDER = 0xC4C4C4;
    private static final int OTHER_NAME = 0x1E5AA8;
    private static final int ME_BG = 0xDCF8C6;
    private static final int ME_BORDER = 0xA8D08D;
    private static final int ME_NAME = 0x2E7D32;
    private static final int TEXT = 0x000000;
    private static final int SCROLLBAR = 0x9A9A9A;

    private static final int MARGIN = 3;
    private static final int PAD = 3;
    private static final int GAP = 4;
    /**
     * Free space on the open side of a bubble (right for others, left for us).
     * Small on purpose: the colours already tell the two sides apart, so the
     * text gets as much width as possible.
     */
    private static final int INDENT = 2;

    private final String title;
    private final String dateLine;
    private final Vector msgs;
    private final Font titleFont = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE);
    private final Font bold = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_MEDIUM);
    private final Font plain = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_MEDIUM);
    /** Message text: bold reads better on the W800i screen (names stand out by colour). */
    private final Font textFont = bold;

    private CommandListener listener;
    private Command fireCommand;

    /** Laid-out bubbles (Bubble), for the current width. */
    private Vector bubbles;
    private int layoutWidth = -1;
    private int contentHeight;
    private int scroll;
    private boolean scrollToEnd = true;

    private static final class Bubble {
        boolean me;
        String name; // null when the name is not shown
        String[] lines;
        int x;
        int y;
        int w;
        int h;
    }

    /**
     * @param title    chat name, first line of the header
     * @param dateLine second line of the header, e.g. "07-Dec-26 08:42" (may be empty)
     * @param msgs     Vector of {@link ChatLines.Msg}, oldest first
     */
    public ChatView(String title, String dateLine, Vector msgs) {
        this.title = title;
        this.dateLine = dateLine != null ? dateLine : "";
        this.msgs = msgs;
    }

    public void setCommandListener(CommandListener l) {
        super.setCommandListener(l);
        listener = l;
    }

    /** Command triggered by the middle (fire) key, or null. */
    public void setFireCommand(Command c) {
        fireCommand = c;
    }

    // ------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------

    private int headerHeight() {
        return 2 + titleFont.getHeight() + (dateLine.length() > 0 ? plain.getHeight() : 0) + 3;
    }

    private void layout(int width) {
        bubbles = new Vector();
        // A single message has nothing to be told apart from: use the full width.
        int maxBubble = width - 2 * MARGIN - (msgs.size() == 1 ? 0 : INDENT);
        int y = headerHeight() + GAP;
        boolean prevMe = false;
        String prevSender = null;
        for (int i = 0; i < msgs.size(); i++) {
            ChatLines.Msg m = (ChatLines.Msg) msgs.elementAt(i);
            Bubble b = new Bubble();
            b.me = m.me;
            boolean sameAsPrevious = prevSender != null && prevMe == m.me
                    && (m.sender.length() == 0 || m.sender.equals(prevSender));
            b.name = !sameAsPrevious && m.sender.length() > 0 ? m.sender : null;
            Vector lines = wrap(m.text, textFont, maxBubble - 2 * PAD);
            b.lines = new String[lines.size()];
            lines.copyInto(b.lines);

            int textW = b.name != null ? bold.stringWidth(b.name) : 0;
            for (int l = 0; l < b.lines.length; l++) {
                textW = Math.max(textW, textFont.stringWidth(b.lines[l]));
            }
            b.w = Math.min(maxBubble, textW + 2 * PAD);
            b.h = 2 * PAD + b.lines.length * textFont.getHeight() + (b.name != null ? bold.getHeight() : 0);
            b.x = m.me ? width - MARGIN - b.w : MARGIN;
            b.y = y;
            y += b.h + GAP;
            bubbles.addElement(b);
            prevMe = m.me;
            if (m.sender.length() > 0) {
                prevSender = m.sender;
            } else if (prevSender == null) {
                prevSender = "";
            }
        }
        contentHeight = y;
        layoutWidth = width;
    }

    /** Word wrap; words longer than a line are broken. */
    static Vector wrap(String text, Font font, int width) {
        Vector out = new Vector();
        if (text == null || text.length() == 0) {
            out.addElement("");
            return out;
        }
        StringBuffer line = new StringBuffer();
        int i = 0;
        int n = text.length();
        while (i < n) {
            int sp = text.indexOf(' ', i);
            String word = sp >= 0 ? text.substring(i, sp) : text.substring(i);
            i = sp >= 0 ? sp + 1 : n;
            String candidate = line.length() == 0 ? word : line.toString() + " " + word;
            if (font.stringWidth(candidate) <= width) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (line.length() > 0) {
                out.addElement(line.toString());
                line.setLength(0);
            }
            // The word alone may still be too long: break it.
            while (font.stringWidth(word) > width && word.length() > 1) {
                int cut = word.length() - 1;
                while (cut > 1 && font.stringWidth(word.substring(0, cut)) > width) {
                    cut--;
                }
                out.addElement(word.substring(0, cut));
                word = word.substring(cut);
            }
            line.append(word);
        }
        if (line.length() > 0 || out.isEmpty()) {
            out.addElement(line.toString());
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Painting
    // ------------------------------------------------------------------

    protected void paint(Graphics g) {
        int w = getWidth();
        int h = getHeight();
        if (layoutWidth != w || bubbles == null) {
            layout(w);
        }
        int maxScroll = Math.max(0, contentHeight - h);
        if (scrollToEnd) {
            scroll = maxScroll;
            scrollToEnd = false;
        }
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        g.setColor(WHITE);
        g.fillRect(0, 0, w, h);

        for (int i = 0; i < bubbles.size(); i++) {
            Bubble b = (Bubble) bubbles.elementAt(i);
            int y = b.y - scroll;
            if (y + b.h < 0 || y > h) {
                continue;
            }
            g.setColor(b.me ? ME_BG : OTHER_BG);
            g.fillRoundRect(b.x, y, b.w, b.h, 6, 6);
            g.setColor(b.me ? ME_BORDER : OTHER_BORDER);
            g.drawRoundRect(b.x, y, b.w - 1, b.h - 1, 6, 6);
            int ty = y + PAD;
            if (b.name != null) {
                g.setFont(bold);
                g.setColor(b.me ? ME_NAME : OTHER_NAME);
                if (b.me) {
                    g.drawString(b.name, b.x + b.w - PAD, ty, Graphics.TOP | Graphics.RIGHT);
                } else {
                    g.drawString(b.name, b.x + PAD, ty, Graphics.TOP | Graphics.LEFT);
                }
                ty += bold.getHeight();
            }
            g.setFont(textFont);
            g.setColor(TEXT);
            for (int l = 0; l < b.lines.length; l++) {
                g.drawString(b.lines[l], b.x + PAD, ty, Graphics.TOP | Graphics.LEFT);
                ty += textFont.getHeight();
            }
        }

        // Header on top of the scrolled content.
        int hh = headerHeight();
        g.setColor(HEADER_BG);
        g.fillRect(0, 0, w, hh);
        g.setFont(titleFont);
        g.setColor(HEADER_FG);
        g.drawString(fit(title, titleFont, w - 6), 3, 2, Graphics.TOP | Graphics.LEFT);
        if (dateLine.length() > 0) {
            g.setFont(plain);
            g.setColor(HEADER_SUB);
            g.drawString(fit(dateLine, plain, w - 6), 3, 2 + titleFont.getHeight(), Graphics.TOP | Graphics.LEFT);
        }

        // Scroll bar when the chat is longer than the screen.
        if (maxScroll > 0) {
            int track = h - hh;
            int bar = Math.max(8, track * h / contentHeight);
            int pos = hh + (track - bar) * scroll / maxScroll;
            g.setColor(SCROLLBAR);
            g.fillRect(w - 2, pos, 2, bar);
        }
    }

    private static String fit(String s, Font f, int width) {
        if (f.stringWidth(s) <= width) {
            return s;
        }
        while (s.length() > 1 && f.stringWidth(s + "...") > width) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "...";
    }

    // ------------------------------------------------------------------
    // Keys
    // ------------------------------------------------------------------

    protected void keyPressed(int keyCode) {
        handleKey(keyCode);
    }

    protected void keyRepeated(int keyCode) {
        handleKey(keyCode);
    }

    private void handleKey(int keyCode) {
        int action;
        try {
            action = getGameAction(keyCode);
        } catch (IllegalArgumentException e) {
            return; // soft keys etc.
        }
        int step = textFont.getHeight() * 2;
        if (action == UP) {
            scroll -= step;
            repaint();
        } else if (action == DOWN) {
            scroll += step;
            repaint();
        } else if (action == FIRE && fireCommand != null && listener != null) {
            listener.commandAction(fireCommand, this);
        }
    }

    protected void sizeChanged(int w, int h) {
        layoutWidth = -1;
        scrollToEnd = true;
        repaint();
    }
}
