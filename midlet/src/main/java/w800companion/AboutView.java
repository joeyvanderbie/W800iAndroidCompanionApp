package w800companion;

import java.util.Vector;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

/**
 * "About" screen: what the app is, who made it, how to use it. Drawn on a
 * white background like {@link ChatView}, so it is readable with any phone
 * theme; the joystick scrolls.
 */
public final class AboutView extends Canvas {

    private static final int WHITE = 0xFFFFFF;
    private static final int HEADER_BG = 0x1E5AA8;
    private static final int HEADER_FG = 0xFFFFFF;
    private static final int HEADER_SUB = 0xC8D8F0;
    private static final int HEADING = 0x1E5AA8;
    private static final int TEXT = 0x000000;
    private static final int SCROLLBAR = 0x9A9A9A;
    private static final int MARGIN = 4;

    /** Paragraph kinds. */
    private static final int HEADING_PARA = 0;
    private static final int TEXT_PARA = 1;

    private final String title;
    private final String subtitle;
    private final Vector paras = new Vector(); // Object[] {Integer kind, String text}

    private final Font titleFont = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE);
    private final Font bold = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_MEDIUM);
    private final Font plain = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_MEDIUM);

    private Vector lines;      // Object[] {Font, Integer color, String text, Integer gapBefore}
    private int layoutWidth = -1;
    private int contentHeight;
    private int scroll;

    public AboutView(String title, String subtitle) {
        this.title = title;
        this.subtitle = subtitle;
    }

    public void heading(String text) {
        paras.addElement(new Object[] {new Integer(HEADING_PARA), text});
        layoutWidth = -1;
    }

    public void text(String text) {
        paras.addElement(new Object[] {new Integer(TEXT_PARA), text});
        layoutWidth = -1;
    }

    private int headerHeight() {
        return 2 + titleFont.getHeight() + plain.getHeight() + 3;
    }

    private void layout(int width) {
        lines = new Vector();
        int y = headerHeight() + 4;
        for (int p = 0; p < paras.size(); p++) {
            Object[] para = (Object[]) paras.elementAt(p);
            boolean heading = ((Integer) para[0]).intValue() == HEADING_PARA;
            Font font = heading ? bold : plain;
            int gap = heading && p > 0 ? 6 : 2;
            Vector wrapped = ChatView.wrap((String) para[1], font, width - 2 * MARGIN - 3);
            for (int i = 0; i < wrapped.size(); i++) {
                lines.addElement(new Object[] {font, new Integer(heading ? HEADING : TEXT),
                    wrapped.elementAt(i), new Integer(i == 0 ? gap : 0)});
                y += (i == 0 ? gap : 0) + font.getHeight();
            }
        }
        contentHeight = y + 4;
        layoutWidth = width;
    }

    /** Set when drawing failed, shown on screen so it can be reported. */
    private String paintError;

    protected void paint(Graphics g) {
        try {
            paintContent(g);
        } catch (Throwable t) {
            paintError = t.toString();
            g.setColor(WHITE);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(TEXT);
            g.setFont(Font.getDefaultFont());
            g.drawString(title, 2, 2, Graphics.TOP | Graphics.LEFT);
            g.drawString(T.t("Error") + ":", 2, 20, Graphics.TOP | Graphics.LEFT);
            g.drawString(paintError, 2, 38, Graphics.TOP | Graphics.LEFT);
        }
    }

    private void paintContent(Graphics g) {
        int w = getWidth();
        int h = getHeight();
        if (layoutWidth != w || lines == null) {
            layout(w);
        }
        int maxScroll = Math.max(0, contentHeight - h);
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        g.setColor(WHITE);
        g.fillRect(0, 0, w, h);

        int y = headerHeight() + 4 - scroll;
        for (int i = 0; i < lines.size(); i++) {
            Object[] l = (Object[]) lines.elementAt(i);
            Font font = (Font) l[0];
            y += ((Integer) l[3]).intValue();
            if (y + font.getHeight() >= 0 && y <= h) {
                g.setFont(font);
                g.setColor(((Integer) l[1]).intValue());
                g.drawString((String) l[2], MARGIN, y, Graphics.TOP | Graphics.LEFT);
            }
            y += font.getHeight();
        }

        int hh = headerHeight();
        g.setColor(HEADER_BG);
        g.fillRect(0, 0, w, hh);
        g.setFont(titleFont);
        g.setColor(HEADER_FG);
        g.drawString(title, 3, 2, Graphics.TOP | Graphics.LEFT);
        g.setFont(plain);
        g.setColor(HEADER_SUB);
        g.drawString(subtitle, 3, 2 + titleFont.getHeight(), Graphics.TOP | Graphics.LEFT);

        if (maxScroll > 0) {
            int track = h - hh;
            int bar = Math.max(8, track * h / contentHeight);
            int pos = hh + (track - bar) * scroll / maxScroll;
            g.setColor(SCROLLBAR);
            g.fillRect(w - 2, pos, 2, bar);
        }
    }

    protected void keyPressed(int keyCode) {
        scrollBy(keyCode);
    }

    protected void keyRepeated(int keyCode) {
        scrollBy(keyCode);
    }

    private void scrollBy(int keyCode) {
        int action;
        try {
            action = getGameAction(keyCode);
        } catch (IllegalArgumentException e) {
            return;
        }
        int step = plain.getHeight() * 2;
        if (action == UP) {
            scroll -= step;
            repaint();
        } else if (action == DOWN) {
            scroll += step;
            repaint();
        }
    }

    protected void sizeChanged(int w, int h) {
        layoutWidth = -1;
        repaint();
    }
}
